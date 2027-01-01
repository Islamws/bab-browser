//! Bab's bridge to adblock-rust, the blocking engine Brave makes (MPL-2.0,
//! https://github.com/brave/adblock-rust), used here unchanged as a library.
//!
//! Three calls, all from `RustAds` in the app: build an engine from the lists'
//! text, ask it about one request, and let an old engine go. An engine is a
//! plain pointer handed to Kotlin as a number.

use adblock::{request::Request, Engine};
use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jlong, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;

/// Builds an engine from the text of the lists. 0 when it could not.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_islamws_bab_RustAds_nativeLoad(
    mut env: JNIEnv,
    _class: JClass,
    rules: JString,
) -> jlong {
    let text: String = match env.get_string(&rules) {
        Ok(s) => s.into(),
        Err(_) => return 0,
    };
    let engine = Engine::new_with_list_text(text);
    Box::into_raw(Box::new(engine)) as jlong
}

/// True when the request should be stopped: a rule blocks it and no
/// exception lets it through.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_islamws_bab_RustAds_nativeBlocks(
    mut env: JNIEnv,
    _class: JClass,
    engine: jlong,
    url: JString,
    page: JString,
    kind: JString,
) -> jboolean {
    if engine == 0 {
        return JNI_FALSE;
    }
    let engine = unsafe { &*(engine as *const Engine) };
    let read = |env: &mut JNIEnv, s: &JString| -> Option<String> { env.get_string(s).ok().map(|s| s.into()) };
    let (Some(url), Some(page), Some(kind)) = (read(&mut env, &url), read(&mut env, &page), read(&mut env, &kind)) else {
        return JNI_FALSE;
    };
    match Request::new(&url, &page, &kind, "GET") {
        Ok(request) if engine.check_network_request(&request).should_block() => JNI_TRUE,
        _ => JNI_FALSE,
    }
}

/// Lets an engine go. Called only once no tab can still be asking it.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_islamws_bab_RustAds_nativeFree(_env: JNIEnv, _class: JClass, engine: jlong) {
    if engine != 0 {
        drop(unsafe { Box::from_raw(engine as *mut Engine) });
    }
}
