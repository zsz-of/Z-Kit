/// App runtime: shared state owned by a single ChangeNotifier.
/// Layers: types -> config -> repo -> service -> runtime -> UI.
library;

import 'dart:io';

import 'package:flutter/foundation.dart';

import '../config/host_config.dart';
import '../repo/core_bridge.dart';
import '../repo/zkit_repository.dart';
import '../service/platform_installer.dart';
import '../service/update_service.dart';
import '../types/models.dart';

class AppRuntime extends ChangeNotifier {
  AppRuntime({required this.hostConfig, CoreBridge? bridge})
      : repository = ZkitRepository(bridge ?? CoreBridge(), hostConfig) {
    updateService = UpdateService(repository, TargetPlatformKind.android);
  }

  final HostConfig hostConfig;
  final ZkitRepository repository;
  late final UpdateService updateService;
  final PlatformInstaller installer = PlatformInstaller();

  /// APK ready and permission granted: hand off to the system installer.
  Future<void> installDownloaded(String path) async {
    try {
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
      if (result.state == AuthState.authorized && result.token != null) {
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
    notifyListeners();
    try {
      _update = updateService.check();
      _downloadedPath = null;
      setStatus(_update == null ? '当前已是最新版本' : '发现新版本 ${_update!.version}');
    } on ZkitCoreException catch (e) {
      setStatus('检查失败：${e.message}', isError: true);
    } finally {
      _busy = false;
      notifyListeners();
    }
  }

  void downloadUpdate(UpdateChannel channel) {
    final info = _update;
    if (info == null) return;
    _busy = true;
    notifyListeners();
    try {
      final dir = Directory.systemTemp;
      final destination = '${dir.path}${Platform.pathSeparator}zkit-update-${info.version}.${info.installerKind}';
      final downloaded = updateService.download(
        info, channel: channel, destination: destination,
      );
      _downloadedPath = downloaded.path;
      setStatus('已下载并校验 SHA-256：${downloaded.sha256.substring(0, 12)}…');
    } on ZkitCoreException catch (e) {
      setStatus('下载失败：${e.message}', isError: true);
    } finally {
      _busy = false;
      notifyListeners();
    }
  }
}
