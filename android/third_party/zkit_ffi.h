#ifndef ZKIT_FFI_H
#define ZKIT_FFI_H

// Z-Kit Rust core C ABI. Every call returns a UTF-8 JSON string that must be
// released with zkit_free. See Core/crates/zkit-ffi/src/lib.rs.
typedef char zkit_char;

zkit_char *zkit_call(const zkit_char *operation, const zkit_char *payload);
void zkit_free(zkit_char *ptr);

#endif // ZKIT_FFI_H
