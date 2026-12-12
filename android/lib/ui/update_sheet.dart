// Copyright (C) 2026 zsz. GPL-3.0-or-later.
import 'package:flutter/cupertino.dart';
import 'package:liquid_glass_widgets/liquid_glass_widgets.dart';
import 'package:provider/provider.dart';

import '../src/runtime/app_runtime.dart';

/// Fitted solid sheet: update channels + download / install actions.
class UpdateSheet extends StatelessWidget {
  const UpdateSheet({super.key});

  @override
  Widget build(BuildContext context) {
    // Watch the provider so download progress / install button update live.
    final runtime = context.watch<AppRuntime>();
    final update = runtime.update;
    final statusColor = CupertinoDynamicColor.resolve(
      runtime.isError ? CupertinoColors.systemRed : CupertinoColors.activeGreen,
      context,
    );
    final bottom = MediaQuery.viewPaddingOf(context).bottom + 12;

    return SafeArea(
      bottom: true,
      child: ConstrainedBox(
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
              Text(
                update.notes.isEmpty ? '暂无更新说明' : update.notes,
                maxLines: 5,
                overflow: TextOverflow.ellipsis,
              ),
              const SizedBox(height: 16),
              GlassButton.custom(
                onTap: runtime.downloadFromLanzou,
                surfaceStyle: GlassSurfaceStyle.solid,
                child: const Text('从蓝奏云下载并安装（加速）'),
              ),
              const SizedBox(height: 8),
              GlassButton.custom(
                onTap: runtime.downloadFromGithub,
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
                child: Text(runtime.message!, style: TextStyle(color: statusColor)),
              ),
            SizedBox(height: bottom),
          ],
        ),
      ),
    );
  }
}
