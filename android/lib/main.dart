// Copyright (C) 2026 zsz. GPL-3.0-or-later.
import 'package:flutter/cupertino.dart';
import 'package:flutter/material.dart' show Theme;
import 'package:liquid_glass_widgets/liquid_glass_widgets.dart';
import 'package:provider/provider.dart';

import 'src/config/host_config.dart';
import 'src/runtime/app_runtime.dart';
import 'ui/home_screen.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  await LiquidGlassWidgets.initialize();
  final config = await HostConfig.load();
  final runtime = AppRuntime(hostConfig: config)..bootstrap();

  runApp(
    LiquidGlassWidgets.wrap(
      adaptiveQuality: true,
      respectSystemAccessibility: true,
      brightnessResolver: Theme.maybeBrightnessOf,
      theme: const GlassThemeData(),
      child: ChangeNotifierProvider<AppRuntime>.value(
        value: runtime,
        child: const ZkitApp(),
      ),
    ),
  );
}

class ZkitApp extends StatelessWidget {
  const ZkitApp({super.key});

  @override
  Widget build(BuildContext context) {
    return CupertinoApp(
      debugShowCheckedModeBanner: false,
      title: 'Z-Kit',
      theme: const CupertinoThemeData(primaryColor: CupertinoColors.systemBlue),
      home: const HomeScreen(),
    );
  }
}
