// Copyright (C) 2026 zsz. GPL-3.0-or-later.
import 'package:flutter/cupertino.dart';
import 'package:liquid_glass_widgets/liquid_glass_widgets.dart';

import '../src/runtime/app_runtime.dart';
import '../src/service/update_service.dart';

/// Settings screen: account, about and in-app update with channel choice.
class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key, required this.runtime});

  final AppRuntime runtime;

  void _showUpdateSheet(BuildContext context) {
    GlassModalSheet.show(
      context: context,
      detents: const {GlassSheetDetent.fitted},
      surfaceStyle: GlassSurfaceStyle.solid,
      builder: (_) => UpdateSheet(runtime: runtime),
    );
  }

  @override
  Widget build(BuildContext context) {
    final user = runtime.user;
    final update = runtime.update;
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
              trailing: const Text(''),
              onTap: () {
                if (user == null) {
                  runtime.login();
                } else {
                  runtime.logout();
                }
              },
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
              subtitle: const Text('版本 0.3.0 · 开发者 zsz'),
            ),
            GlassListTile(
              leading: const Icon(CupertinoIcons.arrow_down_circle_fill),
              title: const Text('检查更新'),
              subtitle: Text(update == null ? '当前已是最新版本' : '发现新版本 ${update.version}'),
              trailing: runtime.busy
                  ? const CupertinoActivityIndicator()
                  : GlassListTile.chevron,
              onTap: runtime.busy ? null : () => _showUpdateSheet(context),
            ),
          ],
        ),
        if (runtime.message != null)
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
            child: Text(
              runtime.message!,
              style: TextStyle(
                color: runtime.isError ? CupertinoColors.systemRed : CupertinoColors.activeGreen,
              ),
            ),
          ),
        const SizedBox(height: 24),
        const Padding(
          padding: EdgeInsets.symmetric(horizontal: 16),
          child: Text(
            'Rust 核心唯一真源 · Flutter 液态玻璃界面',
            style: TextStyle(fontSize: 12, color: CupertinoColors.secondaryLabel),
          ),
        ),
      ],
    );
  }
}

/// Fitted sheet body: update channels. Kept in its own file section for 1-screen-per-file clarity.
class UpdateSheet extends StatelessWidget {
  const UpdateSheet({super.key, required this.runtime});

  final AppRuntime runtime;

  @override
  Widget build(BuildContext context) {
    final update = runtime.update;
    return ConstrainedBox(
      constraints: const BoxConstraints(minHeight: 260),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          const SizedBox(height: 12),
          const Text('检查更新', style: TextStyle(fontSize: 20, fontWeight: FontWeight.w600)),
          const SizedBox(height: 12),
          if (update == null)
            const Text('当前已是最新版本')
          else ...[
            Text('发现新版本 ${update.version}', style: const TextStyle(fontSize: 16)),
            const SizedBox(height: 8),
            Text(update.notes.isEmpty ? '暂无更新说明' : update.notes, maxLines: 5),
            const SizedBox(height: 16),
            GlassButton.custom(
              onTap: () => runtime.downloadUpdate(UpdateChannel.lanzou),
              surfaceStyle: GlassSurfaceStyle.solid,
              child: const Text('从蓝奏云下载并安装（加速）'),
            ),
            const SizedBox(height: 8),
            GlassButton.custom(
              onTap: () => runtime.downloadUpdate(UpdateChannel.github),
              surfaceStyle: GlassSurfaceStyle.solid,
              child: const Text('从 GitHub 下载并安装'),
            ),
            if (runtime.downloadedPath != null)
              Padding(
                padding: const EdgeInsets.only(top: 8),
                child: GlassButton.custom(
                  onTap: () => runtime.installDownloaded(runtime.downloadedPath!),
                  surfaceStyle: GlassSurfaceStyle.solid,
                  child: const Text('安装已下载的版本'),
                ),
              ),
          ],
          if (runtime.message != null)
            Padding(
              padding: const EdgeInsets.only(top: 12),
              child: Text(
                runtime.message!,
                style: TextStyle(
                  color: runtime.isError ? CupertinoColors.systemRed : CupertinoColors.activeGreen,
                ),
              ),
            ),
          const SizedBox(height: 24),
        ],
      ),
    );
  }
}
