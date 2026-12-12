// Copyright (C) 2026 zsz. GPL-3.0-or-later.
import 'package:flutter_test/flutter_test.dart';

import 'package:zkit/src/config/host_config.dart';
import 'package:zkit/src/repo/zkit_repository.dart';
import 'package:zkit/src/types/models.dart';

void main() {
  setUp(HostConfig.resetForTest);

  test('model display name falls back to login', () {
    expect(User(login: 'zsz-of', name: null).displayName, 'zsz-of');
    expect(User(login: 'zsz-of', name: 'zsz').displayName, 'zsz');
  });

  test('platform identity maps to Rust core platform names and LanZou labels', () {
    expect(TargetPlatformKind.android.coreName, 'android-arm64');
    expect(TargetPlatformKind.windows.coreName, 'windows-x64');
    expect(TargetPlatformKind.android.lanzouLabel, 'Android');
    expect(TargetPlatformKind.windows.lanzouLabel, 'Windows');
  });

  test('auth states carry the core protocol strings', () {
    expect(AuthState.authorized.value, 'AUTHORIZED');
    expect(AuthState.pending.value, 'PENDING');
    expect(UpdateChannel.values, [UpdateChannel.lanzou, UpdateChannel.github]);
  });

  test('host config defaults are explicit', () {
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
