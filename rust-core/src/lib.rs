//! Pure Rust core extracted from SmsForwarder's ServerChan sender.
//!
//! The Kotlin layer remains responsible for HTTP, logging and message
//! templates. This crate owns the security-sensitive URL routing rules and
//! the sender-type allow-list, and exposes them to Android through JNI.

use std::fmt;

pub mod render;

pub const TYPE_SERVERCHAN: i32 = 6;
pub const TYPE_SMS: i32 = 8;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CoreError {
    EmptySendKey,
    InvalidMaxSendKey,
    InvalidSc3SendKey,
}

impl CoreError {
    pub fn message(self) -> &'static str {
        match self {
            CoreError::EmptySendKey => "ServerChan SendKey cannot be empty",
            CoreError::InvalidMaxSendKey => "Invalid ServerChan Max SendKey format",
            CoreError::InvalidSc3SendKey => "Invalid ServerChan 3 SendKey format",
        }
    }
}

impl fmt::Display for CoreError {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str(self.message())
    }
}

impl std::error::Error for CoreError {}

/// Only SMS and ServerChan are supported local sender types.
pub fn is_supported_sender_type(sender_type: i32) -> bool {
    matches!(sender_type, TYPE_SERVERCHAN | TYPE_SMS)
}

/// Validate a ServerChan Max key: `scx-<uid>-<token>`.
///
/// Mirrors `^scx-([1-9][0-9]{0,19})-(.+)$`: the UID is 1-20 decimal digits
/// without a leading zero, and the token must be non-empty. The token is
/// case-sensitive and may contain further hyphens.
fn is_valid_max_key(send_key: &str) -> bool {
    let Some(rest) = send_key.strip_prefix("scx-") else {
        return false;
    };
    let Some((uid, token)) = rest.split_once('-') else {
        return false;
    };
    if uid.is_empty() || uid.len() > 20 || !uid.bytes().all(|b| b.is_ascii_digit()) {
        return false;
    }
    if uid.as_bytes()[0] == b'0' {
        return false;
    }
    !token.is_empty() && !token.contains(['\n', '\r'])
}

/// Extract the numeric UID from a ServerChan 3 key (`sctp<uid>t...`).
fn sc3_uid(send_key: &str) -> Option<&str> {
    let bytes = send_key.as_bytes();
    if bytes.len() < 5 || !bytes[..4].eq_ignore_ascii_case(b"sctp") {
        return None;
    }
    let rest = &send_key[4..];
    let digit_count = rest.bytes().take_while(|b| b.is_ascii_digit()).count();
    if digit_count == 0 {
        return None;
    }
    let after_digits = &rest[digit_count..];
    if after_digits.starts_with('t') || after_digits.starts_with('T') {
        Some(&rest[..digit_count])
    } else {
        None
    }
}

/// Build the ServerChan request URL, preserving the SendKey's original case.
///
/// Max and ServerChan 3 keys never silently fall back to the Turbo endpoint:
/// malformed keys return an error whose message does not contain the key.
pub fn build_request_url(raw_send_key: &str) -> Result<String, CoreError> {
    let send_key = raw_send_key.trim();
    if send_key.is_empty() {
        return Err(CoreError::EmptySendKey);
    }
    if send_key.starts_with("scx-") {
        if !is_valid_max_key(send_key) {
            return Err(CoreError::InvalidMaxSendKey);
        }
        let uid = send_key[4..]
            .split_once('-')
            .map(|(uid, _)| uid)
            .unwrap_or_default();
        return Ok(format!("https://{uid}.max.ft07.com/{send_key}.send"));
    }
    let prefix = send_key.as_bytes();
    if prefix.len() >= 4 && prefix[..4].eq_ignore_ascii_case(b"sctp") {
        let uid = sc3_uid(send_key).ok_or(CoreError::InvalidSc3SendKey)?;
        return Ok(format!("https://{uid}.push.ft07.com/send/{send_key}.send"));
    }
    Ok(format!("https://sctapi.ftqq.com/{send_key}.send"))
}

/// Mask everything between the last slash and the optional `.send` suffix.
pub fn redact_request_url(request_url: &str) -> String {
    let Some(last_slash) = request_url.rfind('/') else {
        return "***".to_owned();
    };
    let suffix = if request_url.ends_with(".send") {
        ".send"
    } else {
        ""
    };
    format!("{}***{}", &request_url[..=last_slash], suffix)
}

#[cfg(test)]
mod tests {
    use super::*;

    const FAKE_MAX_KEY: &str = "scx-12345-AbCdEf";
    const FAKE_SC3_KEY: &str = "sctp12345tRustPilotDummy";
    const FAKE_TURBO_KEY: &str = "SCT12345TRustPilotDummy";

    #[test]
    fn routes_max_key_preserving_case() {
        assert_eq!(
            build_request_url(FAKE_MAX_KEY).unwrap(),
            format!("https://12345.max.ft07.com/{FAKE_MAX_KEY}.send")
        );
    }

    #[test]
    fn trims_whitespace_for_all_key_types() {
        assert_eq!(
            build_request_url(&format!("  {FAKE_MAX_KEY} \n")).unwrap(),
            format!("https://12345.max.ft07.com/{FAKE_MAX_KEY}.send")
        );
        assert_eq!(
            build_request_url(&format!("  {FAKE_SC3_KEY}  ")).unwrap(),
            format!("https://12345.push.ft07.com/send/{FAKE_SC3_KEY}.send")
        );
        assert_eq!(
            build_request_url(&format!("\t{FAKE_TURBO_KEY} ")).unwrap(),
            format!("https://sctapi.ftqq.com/{FAKE_TURBO_KEY}.send")
        );
    }

    #[test]
    fn supports_boundary_max_uid_lengths() {
        assert_eq!(
            build_request_url("scx-1-a").unwrap(),
            "https://1.max.ft07.com/scx-1-a.send"
        );
        let uid = "12345678901234567890";
        let key = format!("scx-{uid}-AbCdEf");
        assert_eq!(
            build_request_url(&key).unwrap(),
            format!("https://{uid}.max.ft07.com/{key}.send")
        );
    }

    #[test]
    fn routes_sc3_key() {
        assert_eq!(
            build_request_url(FAKE_SC3_KEY).unwrap(),
            format!("https://12345.push.ft07.com/send/{FAKE_SC3_KEY}.send")
        );
    }

    #[test]
    fn routes_turbo_key() {
        assert_eq!(
            build_request_url(FAKE_TURBO_KEY).unwrap(),
            format!("https://sctapi.ftqq.com/{FAKE_TURBO_KEY}.send")
        );
    }

    #[test]
    fn rejects_invalid_max_keys_without_fallback_or_leak() {
        for bad_key in [
            "scx-0-abc",
            "scx-abc-def",
            "scx-1-",
            "scx-1",
            "scx-",
            "scx-01-abc",
            "scx-123456789012345678901-abc",
        ] {
            let err = build_request_url(bad_key).unwrap_err();
            let msg = err.message();
            assert!(!msg.contains("sctapi.ftqq.com"));
            assert!(!msg.contains(bad_key));
        }
    }

    #[test]
    fn rejects_invalid_sc3_and_empty_keys_without_fallback_or_leak() {
        for bad_key in ["sctp-invalid", "sctp12345", "sctpabc", "", "   "] {
            let err = build_request_url(bad_key).unwrap_err();
            let msg = err.message();
            assert!(!msg.contains("sctapi.ftqq.com"));
            if !bad_key.trim().is_empty() {
                assert!(!msg.contains(bad_key));
            }
        }
    }

    #[test]
    fn redacts_send_key_across_all_endpoints() {
        let cases = [
            (FAKE_MAX_KEY, "https://12345.max.ft07.com/***.send"),
            (FAKE_SC3_KEY, "https://12345.push.ft07.com/send/***.send"),
            (FAKE_TURBO_KEY, "https://sctapi.ftqq.com/***.send"),
        ];
        for (key, expected) in cases {
            let redacted = redact_request_url(&build_request_url(key).unwrap());
            assert_eq!(redacted, expected);
            assert!(!redacted.contains(key));
        }
        assert_eq!(redact_request_url("no-slash"), "***");
    }

    #[test]
    fn sender_allow_list_only_accepts_sms_and_serverchan() {
        assert!(is_supported_sender_type(6));
        assert!(is_supported_sender_type(8));
        for other in [
            0,
            1,
            2,
            3,
            4,
            5,
            7,
            9,
            10,
            11,
            12,
            13,
            14,
            15,
            16,
            -1,
            i32::MAX,
        ] {
            assert!(
                !is_supported_sender_type(other),
                "type {other} must be rejected"
            );
        }
    }
}

/// Minimal JNI surface consumed by `ServerchanNative.kt`.
///
/// Java passes/returns UTF-16 strings; the `jni` crate performs the modified
/// UTF-8 conversion. `buildRequestUrl` throws `IllegalArgumentException` on
/// invalid keys, matching the previous Kotlin implementation.
mod jni_bridge {
    use super::*;
    use crate::render::render_for_send_json;
    use jni::objects::{JClass, JString};
    use jni::sys::{jboolean, jint, jstring, JNI_FALSE, JNI_TRUE};
    use jni::JNIEnv;
    use std::panic::{catch_unwind, AssertUnwindSafe};

    fn to_jstring(env: &mut JNIEnv<'_>, value: String) -> jstring {
        env.new_string(value)
            .map(|s| s.into_raw())
            .unwrap_or(std::ptr::null_mut())
    }

    #[no_mangle]
    pub extern "system" fn Java_cn_ppps_forwarder_utils_sender_ServerchanNative_buildRequestUrl(
        mut env: JNIEnv<'_>,
        _class: JClass<'_>,
        raw_send_key: JString<'_>,
    ) -> jstring {
        let input: String = match env.get_string(&raw_send_key) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        match build_request_url(&input) {
            Ok(url) => to_jstring(&mut env, url),
            Err(err) => {
                let _ = env.throw_new("java/lang/IllegalArgumentException", err.message());
                std::ptr::null_mut()
            }
        }
    }

    #[no_mangle]
    pub extern "system" fn Java_cn_ppps_forwarder_utils_sender_ServerchanNative_redactRequestUrl(
        mut env: JNIEnv<'_>,
        _class: JClass<'_>,
        request_url: JString<'_>,
    ) -> jstring {
        let input: String = match env.get_string(&request_url) {
            Ok(s) => s.into(),
            Err(_) => return std::ptr::null_mut(),
        };
        to_jstring(&mut env, redact_request_url(&input))
    }

    #[no_mangle]
    pub extern "system" fn Java_cn_ppps_forwarder_utils_sender_ServerchanNative_isSupportedSenderType(
        _env: JNIEnv<'_>,
        _class: JClass<'_>,
        sender_type: jint,
    ) -> jboolean {
        if is_supported_sender_type(sender_type as i32) {
            JNI_TRUE
        } else {
            JNI_FALSE
        }
    }

    #[no_mangle]
    pub extern "system" fn Java_cn_ppps_forwarder_utils_template_TemplateNative_renderForSend(
        mut env: JNIEnv<'_>,
        _class: JClass<'_>,
        request_json: JString<'_>,
    ) -> jstring {
        let result = catch_unwind(AssertUnwindSafe(|| {
            let input: String = match env.get_string(&request_json) {
                Ok(s) => s.into(),
                Err(_) => return std::ptr::null_mut(),
            };
            let output = render_for_send_json(&input);
            to_jstring(&mut env, output)
        }));
        result.unwrap_or(std::ptr::null_mut())
    }
}
