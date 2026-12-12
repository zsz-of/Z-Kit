/// Z-Kit platform-independent data types used by the Flutter UI.
library;

enum AuthState {
  pending('PENDING'),
  authorized('AUTHORIZED'),
  expired('EXPIRED'),
  denied('DENIED'),
  failed('FAILED');

  const AuthState(this.value);
  final String value;
}

/// UI-facing update channel; kept in Types so UI never imports Service.
enum UpdateChannel { lanzou, github }

class ZkitException implements Exception {
  ZkitException(this.message);
  final String message;
  @override
  String toString() => message;
}

class User {
  const User({required this.login, this.name, this.avatarUrl = ''});
  final String login;
  final String? name;
  final String avatarUrl;
  String get displayName => (name != null && name!.isNotEmpty) ? name! : login;
}

class DeviceAuth {
  const DeviceAuth({
    required this.deviceCode,
    required this.userCode,
    required this.uri,
    required this.interval,
    required this.expiresIn,
  });
  final String deviceCode;
  final String userCode;
  final String uri;
  final int interval;
  final int expiresIn;
}

class AuthResult {
  const AuthResult(this.state, this.token);
  final String state;
  final String? token;
}

class Backup {
  const Backup({
    required this.id,
    required this.fileName,
    required this.size,
    required this.createdAt,
    required this.note,
    required this.format,
  });
  final String id;
  final String fileName;
  final int size;
  final String createdAt;
  final String note;
  final String format;
}

class InstallInfo {
  const InstallInfo({
    this.silentArgs = const [],
    this.restartExecutable,
  });
  final List<String> silentArgs;
  final String? restartExecutable;
}

class UpdateInfo {
  const UpdateInfo({
    required this.version,
    required this.notes,
    required this.releaseUrl,
    required this.downloadUrl,
    required this.assetName,
    required this.assetSize,
    required this.digest,
    required this.installerKind,
    required this.lanzouUrl,
    required this.lanzouPassword,
    required this.install,
  });
  final String version;
  final String notes;
  final String releaseUrl;
  final String downloadUrl;
  final String assetName;
  final int assetSize;
  final String? digest;
  final String installerKind;
  final String? lanzouUrl;
  final String? lanzouPassword;
  final InstallInfo install;
}

class DownloadedUpdate {
  const DownloadedUpdate({
    required this.path,
    required this.sha256,
    required this.install,
  });
  final String path;
  final String sha256;
  final InstallInfo install;
}
