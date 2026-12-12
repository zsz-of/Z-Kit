/// Host-specific configuration loaded from assets/host-config.json.
/// Mirrors the desktop host-config schema (PascalCase keys).
library;

import 'dart:convert';

import 'package:flutter/foundation.dart' show debugPrint;
import 'package:flutter/services.dart';

class HostConfig {
  const HostConfig({
    required this.clientId,
    required this.updateOwner,
    required this.updateRepo,
    required this.author,
    required this.githubUrl,
    required this.wechatLink,
    required this.alipayLink,
  });

  final String clientId;
  final String updateOwner;
  final String updateRepo;
  final String author;
  final String githubUrl;
  final String wechatLink;
  final String alipayLink;

  static HostConfig? _instance;

  static Future<HostConfig> load() async {
    final existing = _instance;
    if (existing != null) return existing;
    try {
      final raw = await rootBundle.loadString('assets/host-config.json');
      final json = jsonDecode(raw) as Map<String, dynamic>;
      String pick(String pascal, String camel, [String fallback = '']) {
        final value = json[pascal] ?? json[camel];
        return (value is String && value.isNotEmpty) ? value : fallback;
      }

      _instance = HostConfig(
        clientId: pick('ClientId', 'clientId'),
        updateOwner: pick('UpdateOwner', 'updateOwner'),
        updateRepo: pick('UpdateRepo', 'updateRepo'),
        author: pick('Author', 'author', 'YOUR_NAME'),
        githubUrl: pick('GitHubUrl', 'githubUrl', 'https://github.com/YOUR_OWNER/YOUR_REPO'),
        wechatLink: pick('WechatLink', 'wechatLink'),
        alipayLink: pick('AlipayLink', 'alipayLink'),
      );
    } catch (e) {
      assert(() {
        // Missing/corrupt host-config is a release-blocking config error.
        debugPrint('Z-Kit host-config.json 加载失败：$e');
        return true;
      }());
      _instance = const HostConfig(
        clientId: '',
        updateOwner: '',
        updateRepo: '',
        author: 'YOUR_NAME',
        githubUrl: 'https://github.com/YOUR_OWNER/YOUR_REPO',
        wechatLink: '',
        alipayLink: '',
      );
    }
    return _instance!;
  }

  static void resetForTest() => _instance = null;
}
