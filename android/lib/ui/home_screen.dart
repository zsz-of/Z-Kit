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
    final runtime = context.watch<AppRuntime>();
    return GlassScaffold(
      // Rich background (gradient), not glass — skill Rule 1.
      background: DecoratedBox(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            colors: [
              CupertinoColors.systemIndigo.withValues(alpha: 0.28),
              CupertinoColors.systemTeal.withValues(alpha: 0.18),
              CupertinoColors.systemBackground.resolveFrom(context),
            ],
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
          ),
        ),
      ),
      contentAwareBrightness: true,
      appBar: GlassAppBar(
        title: const Text('Z-Kit'),
      ),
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
        children: [
          BackupScreen(runtime: runtime),
          SettingsScreen(runtime: runtime),
        ],
      ),
    );
  }
}
