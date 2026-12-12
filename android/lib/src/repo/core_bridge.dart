/// Thin bridge over the Rust core C ABI. Business rules live only in Rust.
library;

import 'dart:convert';
import 'dart:ffi' as ffi;

import 'package:ffi/ffi.dart';

import '../third_party/zkit_ffi.g.dart' as native;

class CoreBridge {
  CoreBridge({native.ZkitNativeBindings? bindings})
      : _bindings = bindings ?? native.ZkitNativeBindings(native.openZkitLibrary());

  final native.ZkitNativeBindings _bindings;

  Map<String, dynamic> call(String operation, [Map<String, dynamic> payload = const {}]) {
    final opPtr = operation.toNativeUtf8();
    final payloadPtr = jsonEncode(payload).toNativeUtf8();
    ffi.Pointer<ffi.Char> resultPtr = ffi.Pointer.fromAddress(0);
    try {
      resultPtr = _bindings.zkit_call(
        opPtr.cast<ffi.Char>(),
        payloadPtr.cast<ffi.Char>(),
      );
      if (resultPtr == ffi.Pointer.fromAddress(0)) {
        throw ZkitCoreException('核心返回空结果');
      }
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
    } on ZkitCoreException {
      rethrow;
    } catch (e) {
      throw ZkitCoreException('核心调用失败：$e');
    } finally {
      if (resultPtr != ffi.Pointer.fromAddress(0)) _bindings.zkit_free(resultPtr);
      calloc.free(opPtr);
      calloc.free(payloadPtr);
    }
  }
}

class ZkitCoreException implements Exception {
  ZkitCoreException(this.message);
  final String message;
  @override
  String toString() => message;
}
