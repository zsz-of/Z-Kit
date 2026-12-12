// Copyright (C) 2026 zsz. GPL-3.0-or-later.
import 'package:flutter/cupertino.dart';
import 'package:liquid_glass_widgets/liquid_glass_widgets.dart';
import 'package:provider/provider.dart';

import '../src/runtime/app_runtime.dart';
import 'update_sheet.dart';

/// Settings screen: account, about and the update entry.
class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final runtime = context.watch<AppRuntime>();
    final config = runtime.hostConfig;
    final user = runtime.user;
    final update = runtime.update;
    final statusColor = CupertinoDynamicColor.resolve(
      runtime.isError ? CupertinoColors.systemRed : CupertinoColors.activeGreen,
      context,
    );
    final caption = CupertinoDynamicColor.resolve(CupertinoColors.secondaryLabel, context);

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
              subtitle: Text(user == null ? '登录 GitHub 以启用备份' : '@${user.login}'),
              onTap: () => user == null ? runtime.login() : runtime.logout(),
            ),
          ],
        ),
        GlassGroupedSection(
          surfaceStyle: GlassSurfaceStyle.solid,
          header: const Text('关于'),
          children: [
            GlassListTile(
              leading: const Icon(CupertinoIcons.info_circle_fill),
              title: const Text('Z-Kit'),
              subtitle: Text('版本 0.3.1 · 开发者 ${config.author}'),
            ),
            GlassListTile(
              leading: const Icon(CupertinoIcons.arrow_down_circle_fill),
              title: const Text('检查更新'),
              subtitle: Text(update == null ? '当前已是最新版本' : '发现新版本 ${update.version}'),
              trailing: runtime.busy ? const CupertinoActivityIndicator() : GlassListTile.chevron,
              onTap: runtime.busy
                  ? null
                  : () {
                      runtime.checkUpdate();
                      _showUpdateSheet(context);
                    },
            ),
          ],
        ),
        if (runtime.message != null)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 8),
            child: Text(runtime.message!, style: TextStyle(color: statusColor)),
          ),
        Padding(
          padding: const EdgeInsets.symmetric(vertical: 24),
          child: Text(
            'Rust 核心唯一真源 · Flutter 液态玻璃界面',
            style: TextStyle(fontSize: 12, color: caption),
          ),
        ),
      ],
    );
  }

  void _showUpdateSheet(BuildContext context) {
    GlassModalSheet.show(
      context: context,
      detents: const {GlassSheetDetent.fitted},
      surfaceStyle: GlassSurfaceStyle.solid,
      builder: (_) => const UpdateSheet(),
    );
  }
}
