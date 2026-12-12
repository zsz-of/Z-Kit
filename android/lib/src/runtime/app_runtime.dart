/// App runtime: single owner of shared state (Types -> Config -> Repo -> Service -> Runtime -> UI).
library;

import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import '../config/host_config.dart';
import '../repo/core_bridge.dart';
import '../repo/zkit_repository.dart';
import '../service/platform_installer.dart';
import '../service/update_service.dart';
import '../types/models.dart';

class AppRuntime extends ChangeNotifier {
  AppRuntime({required this.hostConfig, required this.repository})
      : updateService = UpdateService(repository, TargetPlatformKind.android);

  final HostConfig hostConfig;
  final ZkitRepository repository;
  final UpdateService updateService;
  final PlatformInstaller installer = PlatformInstaller();

  User? _user;
  String? _message;
  bool _isError = false;
  bool _busy = false;
  UpdateInfo? _update;
  String? _downloadedPath;

  User? get user => _user;
  String? get message => _message;
  bool get isError => _isError;
  bool get busy => _busy;
  UpdateInfo? get update => _update;
  String? get downloadedPath => _downloadedPath;

  void bootstrap() {
    _user = repository.currentUser;
    notifyListeners();
  }

  void setStatus(String message, {bool isError = false}) {
    _message = message;
    _isError = isError;
    notifyListeners();
  }

  void clearStatus() {
    _message = null;
    notifyListeners();
  }

  void login() {
    try {
      final auth = repository.startLogin();
      final result = repository.pollLogin(auth);
      if (result.state == AuthState.authorized.value && result.token != null) {
        _user = repository.fetchUser();
        setStatus('登录成功');
      } else {
        setStatus('授权失败：${result.state}', isError: true);
      }
    } on ZkitCoreException catch (e) {
      setStatus('登录失败：${e.message}', isError: true);
    }
  }

  void logout() {
    repository.logout();
    _user = null;
    setStatus('已退出登录');
  }

  void checkUpdate() {
    _busy = true;
    _downloadedPath = null;
    notifyListeners();
    try {
      _update = updateService.check();
      setStatus(_update == null ? '当前已是最新版本' : '发现新版本 ${_update!.version}');
    } on ZkitCoreException catch (e) {
      setStatus('检查失败：${e.message}', isError: true);
    } finally {
      _busy = false;
      notifyListeners();
    }
  }

  Future<void> downloadUpdate(UpdateChannel channel) async {
    final info = _update;
    if (info == null) return;
    _busy = true;
    _downloadedPath = null;
    notifyListeners();
    try {
      final dir = await installer.cacheDir();
      final destination = '$dir${Platform.pathSeparator}zkit-update-${info.version}.${info.installerKind}';
      final downloaded = updateService.download(
        info, channel: channel, destination: destination,
      );
      _downloadedPath = downloaded.path;
      final digest = downloaded.sha256;
      final short = digest.length > 12 ? digest.substring(0, 12) : digest;
      setStatus('已下载并校验 SHA-256：$short…');
    } on ZkitCoreException catch (e) {
      _downloadedPath = null;
      setStatus('下载失败：${e.message}', isError: true);
    } on PlatformException catch (e) {
      _downloadedPath = null;
      setStatus('下载失败：${e.message}', isError: true);
    } finally {
      _busy = false;
      notifyListeners();
    }
  }

  Future<void> installDownloaded(String path) async {
    try {
      if (await installer.needsInstallPermission()) {
        await installer.openInstallPermission();
        setStatus('请授予「安装未知应用」权限后，再点安装');
        return;
      }
      final error = await installer.installApk(path);
      if (error == null) {
        setStatus('已调起系统安装器');
      } else {
        setStatus('安装失败：$error', isError: true);
      }
    } catch (e) {
      setStatus('安装失败：$e', isError: true);
    }
  }

  void downloadFromLanzou() => downloadUpdate(UpdateChannel.lanzou);
  void downloadFromGithub() => downloadUpdate(UpdateChannel.github);
}
