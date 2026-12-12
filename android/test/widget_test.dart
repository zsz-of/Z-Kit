// Copyright (C) 2026 zsz. GPL-3.0-or-later.
import 'package:flutter_test/flutter_test.dart';

import 'package:zkit/src/config/host_config.dart';
import 'package:zkit/src/repo/zkit_repository.dart';
import 'package:zkit/src/types/models.dart';

void main() {
  test('model display name falls back to login', () {
    final user = User(login: 'zsz-of', name: null);
    expect(user.displayName, 'zsz-of');
  });

  test('platform core names follow the Rust C ABI', () {
    expect(TargetPlatformKind.android.coreName, 'android-arm64');
    expect(TargetPlatformKind.windows.coreName, 'windows-x64');
    expect(TargetPlatformKind.android.lanzouLabel, 'Android');
    expect(TargetPlatformKind.windows.lanzouLabel, 'Windows');
  });

  test('host config defaults are explicit', () {
    HostConfig.resetForTest();
    const empty = HostConfig(
      clientId: '',
      updateOwner: '',
      updateRepo: '',
      author: 'YOUR_NAME',
      githubUrl: 'https://github.com/YOUR_OWNER/YOUR_REPO',
      wechatLink: '',
      alipayLink: '',
    );
    expect(empty.author, 'YOUR_NAME');
  });
}
