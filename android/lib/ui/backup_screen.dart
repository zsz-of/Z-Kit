// Copyright (C) 2026 zsz. GPL-3.0-or-later.
import 'package:flutter/cupertino.dart';
import 'package:liquid_glass_widgets/liquid_glass_widgets.dart';
import 'package:provider/provider.dart';

import '../src/runtime/app_runtime.dart';

/// Backup screen: list / account entry. Content cards use solid surfaces.
class BackupScreen extends StatelessWidget {
  const BackupScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final runtime = context.watch<AppRuntime>();
    final user = runtime.user;
    final statusColor = CupertinoDynamicColor.resolve(
      runtime.isError ? CupertinoColors.systemRed : CupertinoColors.activeGreen,
      context,
    );

    return ListView(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 20),
      children: [
        GlassGroupedSection(
          surfaceStyle: GlassSurfaceStyle.solid,
          header: const Text('账户'),
          children: [
            GlassListTile(
              leading: const Icon(CupertinoIcons.person_circle_fill),
              title: Text(user?.displayName ?? '未登录'),
              subtitle: Text(user == null ? '点击设置登录 GitHub' : '@${user.login}'),
              trailing: GlassBadge.dot(
                dotColor: user == null ? CupertinoColors.systemGrey : CupertinoColors.activeGreen,
                child: const SizedBox(width: 8, height: 8),
              ),
              onTap: () {},
            ),
          ],
        ),
        const GlassGroupedSection(
          surfaceStyle: GlassSurfaceStyle.solid,
          header: Text('数据备份'),
          children: [
            GlassListTile(
              leading: Icon(CupertinoIcons.cloud_upload),
              title: Text('上传备份'),
              subtitle: Text('当前 Demo 仅展示列表，上传由 Rust 核心处理'),
            ),
            GlassListTile(
              leading: Icon(CupertinoIcons.folder),
              title: Text('备份仓库'),
              subtitle: Text('zkit-backup-<登录名>'),
            ),
          ],
        ),
        if (runtime.message != null)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 8),
            child: Text(runtime.message!, style: TextStyle(color: statusColor)),
          ),
      ],
    );
  }
}
