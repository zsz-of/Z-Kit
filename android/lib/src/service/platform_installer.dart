/// Platform installer: Android APK install via system intent (FileProvider),
/// Windows silent install via verified Release metadata. Mirrors Z-LC flow.
library;

import 'dart:io';

import 'package:flutter/services.dart';

import '../types/models.dart';

class PlatformInstaller {
  PlatformInstaller({MethodChannel? channel})
      : _channel = channel ?? const MethodChannel('com.zsz.zkit/installer');

  final MethodChannel _channel;

  Future<bool> needsInstallPermission() async {
    if (!Platform.isAndroid) return false;
    final result = await _channel.invokeMethod<bool>('needsInstallPermission');
    return result ?? false;
  }

  Future<void> openInstallPermission() =>
      _channel.invokeMethod<void>('installPermissionIntent');

  /// Returns null on success, otherwise a user-readable error.
  Future<String?> installApk(String path) async {
    try {
      await _channel.invokeMethod<void>('installApk', {'path': path});
      return null;
    } on PlatformException catch (e) {
      return e.message ?? '安装失败';
    }
  }

  /// Windows: download already lives in temp; run the silent command from
  /// verified Release metadata only. Never concatenates user input.
  Future<String> installWindows(DownloadedUpdate downloaded) async {
    final result = await Process.run(
      downloaded.path,
      downloaded.install.silentArgs,
      runInShell: false,
    );
    if (result.exitCode != 0) {
      throw ZkitException('安装程序退出码 ${result.exitCode}：${result.stderr}');
    }
    return '安装完成';
  }
}
