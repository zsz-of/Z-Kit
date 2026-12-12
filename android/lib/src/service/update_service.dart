/// Update flow service: check -> download (GitHub / LanZou) -> install.
/// Mirrors Z-LC's proven update flow; all network/hash/version rules stay in Rust.
library;

import 'dart:io';

import '../repo/zkit_repository.dart';
import '../types/models.dart';

enum UpdateChannel { lanzou, github }

class UpdateProgress {
  const UpdateProgress(this.label, {this.fraction});
  final String label;
  final double? fraction;
}

class UpdateService {
  UpdateService(this._repository, this._platform);

  final ZkitRepository _repository;
  final TargetPlatformKind _platform;

  UpdateInfo? check() => _repository.checkUpdate(_platform);

  DownloadedUpdate download(
    UpdateInfo update, {
    required UpdateChannel channel,
    required String destination,
  }) {
    return _repository.downloadUpdate(
      update,
      _platform,
      destination,
      preferLanzou: channel == UpdateChannel.lanzou,
    );
  }

  /// Android: install happens through the platform installer (system intent).
  /// Windows: download to temp then run the verified silent command.
  Future<String> install(DownloadedUpdate downloaded) async {
    if (_platform == TargetPlatformKind.windows) {
      final args = downloaded.install.silentArgs;
      final result = await Process.run(downloaded.path, args, runInShell: false);
      if (result.exitCode != 0) {
        throw ZkitException('安装程序退出码 ${result.exitCode}：${result.stderr}');
      }
      return '安装完成';
    }
    throw ZkitException('Android 安装由平台安装器执行');
  }

  String tempDestination(UpdateInfo update) {
    final ext = update.installerKind == 'msi' ? 'msi' : 'exe';
    return '${Directory.systemTemp.path}${Platform.pathSeparator}zkit-update-${update.version}.$ext';
  }
}
