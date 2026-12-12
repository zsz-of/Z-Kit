/// Business facade: wraps the Rust core JSON protocol into typed Dart models.
/// Platform-specific link selection lives in [platformLinks].
library;

import '../config/host_config.dart';
import '../types/models.dart';
import 'core_bridge.dart';

class PlatformLinks {
  const PlatformLinks._({
    required this.githubOwner,
    required this.githubRepo,
    required this.lanzouUrl,
    required this.lanzouPassword,
  });

  final String githubOwner;
  final String githubRepo;
  final String? lanzouUrl;
  final String? lanzouPassword;

  /// Android and Windows may ship different OAuth apps / links. The Demo uses
  /// one shared GitHub repo, so both resolve to the same host config values.
  /// Replace these with separate values when publishing platform-specific builds.
  static Future<PlatformLinks> forPlatform({
    required TargetPlatformKind platform,
    required HostConfig config,
  }) async {
    // Release notes carry per-platform tags: [蓝奏云-Windows] / [蓝奏云-Android].
    // The parsed values are supplied by the update service; here we expose the
    // platform identity so the UI can label the channel correctly.
    return PlatformLinks._(
      githubOwner: config.updateOwner,
      githubRepo: config.updateRepo,
      lanzouUrl: null,
      lanzouPassword: null,
    );
  }
}

enum TargetPlatformKind { android, windows }

extension TargetPlatformKindX on TargetPlatformKind {
  String get coreName => switch (this) {
        TargetPlatformKind.android => 'android-arm64',
        TargetPlatformKind.windows => 'windows-x64',
      };
  String get lanzouLabel => switch (this) {
        TargetPlatformKind.android => 'Android',
        TargetPlatformKind.windows => 'Windows',
      };
  String get displayName => switch (this) {
        TargetPlatformKind.android => 'Android',
        TargetPlatformKind.windows => 'Windows',
      };
}

class ZkitRepository {
  ZkitRepository(this._bridge, this._hostConfig);

  final CoreBridge _bridge;
  final HostConfig _hostConfig;

  static const appId = 'zkit-demo';
  static const version = '0.3.0';

  String? _clientIdOverride;
  String? _token;
  String? _account;
  String? _avatar;

  String get clientId {
    final override = _clientIdOverride;
    if (override != null && override.isNotEmpty) return override;
    return _hostConfig.clientId;
  }

  bool get isLoggedIn => _token != null && _token!.isNotEmpty;
  User? get currentUser => (_account == null || _account!.isEmpty)
      ? null
      : User(login: _account!, name: null, avatarUrl: _avatar ?? '');

  void setClientId(String value) => _clientIdOverride = value.trim().isEmpty ? null : value.trim();

  DeviceAuth startLogin() {
    final result = _bridge.call('login_start', {'client_id': clientId});
    return DeviceAuth(
      deviceCode: result['device_code'] as String,
      userCode: result['user_code'] as String,
      uri: result['verification_uri'] as String,
      interval: (result['interval'] as num?)?.toInt() ?? 5,
      expiresIn: (result['expires_in'] as num?)?.toInt() ?? 900,
    );
  }

  AuthResult pollLogin(DeviceAuth auth) {
    final result = _bridge.call('login_poll', {
      'client_id': clientId,
      'device_code': auth.deviceCode,
      'interval': auth.interval,
    });
    final state = result['state'] as String? ?? AuthState.failed;
    final token = state == AuthState.authorized ? result['token'] as String? : null;
    if (token != null && token.isNotEmpty) _token = token;
    return AuthResult(state, token);
  }

  User fetchUser() {
    final result = _bridge.call('user', {'token': _token ?? ''});
    final user = User(
      login: result['login'] as String? ?? '',
      name: result['name'] as String?,
      avatarUrl: result['avatar_url'] as String? ?? '',
    );
    _account = user.login;
    _avatar = user.avatarUrl;
    return user;
  }

  void logout() {
    _token = null;
    _account = null;
    _avatar = null;
  }

  Map<String, dynamic> get _credentials => {
        'token': _token ?? '',
        'owner': _account ?? '',
        'repo': 'zkit-backup-${_account ?? ''}',
        'app_id': appId,
      };

  List<Backup> listBackups() {
    final result = _bridge.call('backup_list', _credentials);
    final backups = result['backups'] as List<dynamic>? ?? const [];
    return backups.whereType<Map<String, dynamic>>().map((b) {
      return Backup(
        id: b['id'] as String? ?? '',
        fileName: b['file_name'] as String? ?? '',
        size: (b['size'] as num?)?.toInt() ?? 0,
        createdAt: b['created_at'] as String? ?? '',
        note: b['note'] as String? ?? '',
        format: b['format'] as String? ?? '',
      );
    }).toList();
  }

  void setNote(String id, String note) {
    final payload = Map<String, dynamic>.from(_credentials)..addAll({'id': id, 'note': note});
    _bridge.call('backup_note', payload);
  }

  void deleteBackup(String id) {
    final payload = Map<String, dynamic>.from(_credentials)..addAll({'id': id});
    _bridge.call('backup_delete', payload);
  }

  void startUpload(String path, String note) {
    final payload = Map<String, dynamic>.from(_credentials)
      ..addAll({'path': path, 'note': note});
    _bridge.call('backup_upload_start', payload);
  }

  Map<String, dynamic> uploadStatus() => _bridge.call('backup_upload_status');

  UpdateInfo? checkUpdate(TargetPlatformKind platform) {
    final result = _bridge.call('update_check', {
      'owner': _hostConfig.updateOwner,
      'repo': _hostConfig.updateRepo,
      'platform': platform.coreName,
      'version': version,
    });
    if (result.isEmpty || (result['version'] as String? ?? '').isEmpty) return null;

    final asset = (result['asset'] as Map<String, dynamic>?) ?? const {};
    final install = (result['install'] as Map<String, dynamic>?) ?? const {};
    final args = (install['silent_args'] as List<dynamic>?) ?? const [];
    return UpdateInfo(
      version: result['version'] as String,
      notes: result['notes'] as String? ?? '',
      releaseUrl: result['release_url'] as String? ?? '',
      downloadUrl: asset['browser_download_url'] as String? ?? '',
      assetName: asset['name'] as String? ?? '',
      digest: asset['digest'] as String?,
      installerKind: result['installer_kind'] as String? ??
          (platform == TargetPlatformKind.android ? 'apk' : 'exe'),
      lanzouUrl: result['lanzou_url'] as String?,
      lanzouPassword: result['lanzou_password'] as String?,
      install: InstallInfo(
        silentArgs: args.map((e) => e.toString()).toList(),
        restartExecutable: install['restart_executable'] as String?,
      ),
    );
  }

  DownloadedUpdate downloadUpdate(
    UpdateInfo update,
    TargetPlatformKind platform,
    String destination, {
    bool preferLanzou = false,
  }) {
    final updateJson = <String, dynamic>{
      'version': update.version,
      'notes': update.notes,
      'release_url': update.releaseUrl,
      'asset': {
        'name': update.assetName,
        'browser_download_url': update.downloadUrl,
        'digest': update.digest,
      },
      'install': {
        'silent_args': update.install.silentArgs,
        'restart_executable': update.install.restartExecutable,
      },
      'installer_kind': update.installerKind,
    };
    if (update.lanzouUrl != null && update.lanzouUrl!.isNotEmpty) {
      updateJson['lanzou_url'] = update.lanzouUrl;
    }
    if (update.lanzouPassword != null && update.lanzouPassword!.isNotEmpty) {
      updateJson['lanzou_password'] = update.lanzouPassword;
    }

    final result = _bridge.call('update_download', {
      'owner': _hostConfig.updateOwner,
      'repo': _hostConfig.updateRepo,
      'platform': platform.coreName,
      'destination': destination,
      'prefer_lanzou': preferLanzou,
      'update': updateJson,
    });
    final install = (result['install'] as Map<String, dynamic>?) ?? const {};
    final args = (install['silent_args'] as List<dynamic>?) ?? const [];
    return DownloadedUpdate(
      path: result['path'] as String? ?? destination,
      sha256: result['sha256'] as String? ?? '',
      install: InstallInfo(
        silentArgs: args.map((e) => e.toString()).toList(),
        restartExecutable: install['restart_executable'] as String?,
      ),
    );
  }
}
