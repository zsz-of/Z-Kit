//! Android JNI 薄桥：把 Kotlin 的字符串入参转成 C ABI 调用，再把 JSON 结果回传。
//! 业务规则全部在 zkit-core / zkit-github / zkit-lanzou，此处不复制任何逻辑。

use jni::JNIEnv;
use jni::objects::{JClass, JString};
use jni::sys::jstring;
use std::ffi::{CStr, CString, c_char};

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_zsz_zkit_core_ZKitBridge_nativeCall<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    operation: JString<'local>,
    payload: JString<'local>,
) -> jstring {
    let operation = match env.get_string(&operation) {
        Ok(value) => value.to_string_lossy().into_owned(),
        Err(_) => {
            return env
                .new_string("{\"error\":\"operation 参数无效\"}")
                .unwrap()
                .into_raw();
        }
    };
    let payload = match env.get_string(&payload) {
        Ok(value) => value.to_string_lossy().into_owned(),
        Err(_) => {
            return env
                .new_string("{\"error\":\"payload 参数无效\"}")
                .unwrap()
                .into_raw();
        }
    };

    let result = bridge_call(&operation, &payload);
    env.new_string(result).unwrap().into_raw()
}

fn bridge_call(operation: &str, payload: &str) -> String {
    let operation_c = match CString::new(operation) {
        Ok(value) => value,
        Err(_) => return "{\"error\":\"operation 含空字节\"}".into(),
    };
    let payload_c = match CString::new(payload) {
        Ok(value) => value,
        Err(_) => return "{\"error\":\"payload 含空字节\"}".into(),
    };
    let pointer: *mut c_char =
        unsafe { zkit_ffi::zkit_call(operation_c.as_ptr(), payload_c.as_ptr()) };
    if pointer.is_null() {
        return "{\"error\":\"核心返回空结果\"}".into();
    }
    let value = unsafe { CStr::from_ptr(pointer) }
        .to_string_lossy()
        .into_owned();
    unsafe { zkit_ffi::zkit_free(pointer) };
    value
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn null_byte_is_rejected_before_ffi() {
        let result = bridge_call("user\0bad", "{}");
        assert!(result.contains("error"));
    }
}
