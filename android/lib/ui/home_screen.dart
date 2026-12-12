// Copyright (C) 2026 zsz. GPL-3.0-or-later.
import 'package:flutter/cupertino.dart';
import 'package:liquid_glass_widgets/liquid_glass_widgets.dart';
import 'package:provider/provider.dart';

import '../src/runtime/app_runtime.dart';
import 'backup_screen.dart';
import 'settings_screen.dart';

/// Liquid-glass shell: GlassScaffold + GlassTabBar.bottom. Glass is used only
/// for navigation chrome; list content uses solid surfaces (skill Rule 1/2).
class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  int _tab = 0;

  @override
  Widget build(BuildContext context) {
    // Provider is the single state owner; watch once here, children watch too.
    context.watch<AppRuntime>();
    final background = CupertinoColors.systemBackground.resolveFrom(context);
    final indigo = CupertinoColors.systemIndigo.resolveFrom(context);
    final teal = CupertinoColors.systemTeal.resolveFrom(context);

    return GlassScaffold(
      // Opaque, brightness-resolved wallpaper. Composite tints over the base
      // so no stray engine clear color bleeds through translucent stops.
      background: SizedBox.expand(
        child: DecoratedBox(
          decoration: BoxDecoration(
            color: background,
            gradient: LinearGradient(
              colors: [
                Color.lerp(background, indigo, 0.28)!,
                Color.lerp(background, teal, 0.18)!,
                background,
              ],
              begin: Alignment.topLeft,
              end: Alignment.bottomRight,
            ),
          ),
        ),
      ),
      appBar: const GlassAppBar(title: Text('Z-Kit')),
      bottomBar: GlassTabBar.bottom(
        selectedIndex: _tab,
        onTabSelected: (index) => setState(() => _tab = index),
        tabs: const [
          GlassTab(icon: Icon(CupertinoIcons.cloud_upload_fill), label: '备份'),
          GlassTab(icon: Icon(CupertinoIcons.gear_alt_fill), label: '设置'),
        ],
      ),
      body: IndexedStack(
        index: _tab,
        children: const [BackupScreen(), SettingsScreen()],
      ),
    );
  }
}
