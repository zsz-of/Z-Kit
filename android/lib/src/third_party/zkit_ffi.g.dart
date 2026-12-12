// Z-Kit Rust core C ABI bindings (two functions).
//
// GENERATED CONTRACT: third_party/zkit_ffi.h + ffigen.yaml describe this ABI.
// ffigen requires libclang, which is unavailable in this build environment, so
// these two lookups are hand-written as a documented fallback. When libclang is
// installed, run `dart run ffigen --config ffigen.yaml` and regenerate.
//
// Copyright (C) 2026 zsz. GPL-3.0-or-later.
//
// ignore_for_file: non_constant_identifier_names
import 'dart:ffi' as ffi;

typedef _CallNative = ffi.Pointer<ffi.Char> Function(
  ffi.Pointer<ffi.Char>,
  ffi.Pointer<ffi.Char>,
);
typedef _CallDart = ffi.Pointer<ffi.Char> Function(
  ffi.Pointer<ffi.Char>,
  ffi.Pointer<ffi.Char>,
);
typedef _FreeNative = ffi.Void Function(ffi.Pointer<ffi.Char>);
typedef _FreeDart = void Function(ffi.Pointer<ffi.Char>);

/// Loads the Rust core shared library shipped in Android jniLibs.
/// On Android, `libzkit_ffi.so` is already on the app's native library path.
ffi.DynamicLibrary openZkitLibrary([String name = 'libzkit_ffi.so']) =>
    ffi.DynamicLibrary.open(name);

class ZkitNativeBindings {
  ZkitNativeBindings(ffi.DynamicLibrary library)
      : _call = library.lookupFunction<_CallNative, _CallDart>('zkit_call'),
        _free = library.lookupFunction<_FreeNative, _FreeDart>('zkit_free');

  final _CallDart _call;
  final _FreeDart _free;

  ffi.Pointer<ffi.Char> zkit_call(
          ffi.Pointer<ffi.Char> operation, ffi.Pointer<ffi.Char> payload) =>
      _call(operation, payload);

  void zkit_free(ffi.Pointer<ffi.Char> ptr) => _free(ptr);
}
