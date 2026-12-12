/// Thin bridge over the Rust core C ABI. Business rules live only in Rust.
library;

import 'dart:convert';
import 'dart:ffi' as ffi;

import 'package:ffi/ffi.dart';

import '../third_party/zkit_ffi.g.dart' as native;

class CoreBridge {
  CoreBridge({ffi.DynamicLibrary? library, native.ZkitNativeBindings? bindings})
      : _bindings = bindings ??
            native.ZkitNativeBindings(library ?? _openLibrary());

  final native.ZkitNativeBindings _bindings;

  static ffi.DynamicLibrary _openLibrary() {
    try {
      return ffi.DynamicLibrary.open('libzkit_ffi.so');
    } catch (e) {
      throw ZkitCoreException(
        '无法加载 Rust 核心 libzkit_ffi.so：请先运行 Core/build-android.ps1 构建并复制原生库（$e）',
      );
    }
  }

  Map<String, dynamic> call(String operation, [Map<String, dynamic> payload = const {}]) {
    ffi.Pointer<Utf8>? opPtr;
    ffi.Pointer<Utf8>? payloadPtr;
    try {
      opPtr = operation.toNativeUtf8();
      payloadPtr = jsonEncode(payload).toNativeUtf8();
      final resultPtr = _bindings.zkit_call(
        opPtr.cast<ffi.Char>(),
        payloadPtr.cast<ffi.Char>(),
      );
      if (resultPtr == ffi.Pointer.fromAddress(0)) {
        throw ZkitCoreException('核心返回空结果');
      }
      try {
        final raw = resultPtr.cast<Utf8>().toDartString();
        final decoded = jsonDecode(raw);
        if (decoded is! Map<String, dynamic>) {
          throw ZkitCoreException('核心返回格式无效');
        }
        final error = decoded['error'];
        if (error is String && error.isNotEmpty) {
          throw ZkitCoreException(error);
        }
        return decoded;
      } finally {
        _bindings.zkit_free(resultPtr);
      }
    } on ZkitCoreException {
      rethrow;
    } catch (e) {
      throw ZkitCoreException('核心调用失败：$e');
    } finally {
      if (opPtr != null) calloc.free(opPtr);
      if (payloadPtr != null) calloc.free(payloadPtr);
    }
  }
}

class ZkitCoreException implements Exception {
  ZkitCoreException(this.message);
  final String message;
  @override
  String toString() => message;
}
