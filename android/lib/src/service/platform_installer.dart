/// Platform installer: Android APK install via system intent (FileProvider).
/// Windows install is handled by the WinUI client, not this Android module.
library;

import 'package:flutter/services.dart';

class PlatformInstaller {
  PlatformInstaller({MethodChannel? channel})
      : _channel = channel ?? const MethodChannel('com.zsz.zkit/installer');

  final MethodChannel _channel;

  /// App-internal cache dir, covered by the cache-path entry in file_paths.xml.
  Future<String> cacheDir() async {
    final path = await _channel.invokeMethod<String>('cacheDir');
    if (path == null || path.isEmpty) {
      throw PlatformException(code: 'NO_CACHE_DIR', message: '无法获取应用缓存目录');
    }
    return path;
  }

  Future<bool> needsInstallPermission() async {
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
}
