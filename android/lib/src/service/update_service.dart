/// Update flow service: check -> download (GitHub / LanZou).
/// Network, version comparison and SHA-256 stay in the Rust core.
library;

import '../repo/zkit_repository.dart';
import '../types/models.dart';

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
}
