//! Ordered plain-text message template rendering for the Android bridge.

use serde::{Deserialize, Serialize};

pub const RENDER_SCHEMA_VERSION: u32 = 1;

#[derive(Debug, Clone, Deserialize, Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct TagValue {
    pub tag: String,
    pub value: String,
}

#[derive(Debug, Clone, Deserialize, Serialize, PartialEq, Eq)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct RenderRequest {
    pub schema_version: u32,
    pub title_template: String,
    pub content_template: String,
    #[serde(default)]
    pub tag_values: Vec<TagValue>,
    #[serde(default)]
    pub regex_replace: String,
}

#[derive(Debug, Clone, Serialize, PartialEq, Eq)]
pub struct RenderResponse {
    pub status: &'static str,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub title: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub content: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub reason: Option<&'static str>,
}

impl RenderResponse {
    fn ok(title: String, content: String) -> Self {
        Self { status: "ok", title: Some(title), content: Some(content), reason: None }
    }

    fn fallback(reason: &'static str) -> Self {
        Self { status: "fallback", title: None, content: None, reason: Some(reason) }
    }
}

pub fn render_for_send(request: &RenderRequest) -> RenderResponse {
    if request.schema_version != RENDER_SCHEMA_VERSION {
        return RenderResponse::fallback("unsupported_schema");
    }
    if !request.regex_replace.is_empty()
        || request.title_template.contains("###")
        || request.content_template.contains("###")
        || request.tag_values.iter().any(|entry| entry.value.contains("###"))
    {
        return RenderResponse::fallback("unsupported_regex");
    }
    for entry in &request.tag_values {
        if entry.tag.is_empty() || !entry.tag.is_ascii() {
            return RenderResponse::fallback("unsupported_tag");
        }
    }

    let mut title = request.title_template.clone();
    let mut content = request.content_template.clone();
    for entry in &request.tag_values {
        title = replace_ascii_case_insensitive(&title, &entry.tag, &entry.value);
        content = replace_ascii_case_insensitive(&content, &entry.tag, &entry.value);
    }
    RenderResponse::ok(title, content)
}

pub fn render_for_send_json(input: &str) -> String {
    let response = match serde_json::from_str::<RenderRequest>(input) {
        Ok(request) => render_for_send(&request),
        Err(_) => RenderResponse::fallback("invalid_request"),
    };
    serde_json::to_string(&response)
        .unwrap_or_else(|_| "{\"status\":\"fallback\",\"reason\":\"serialization_error\"}".to_owned())
}

fn replace_ascii_case_insensitive(haystack: &str, needle: &str, replacement: &str) -> String {
    if needle.is_empty() || !needle.is_ascii() {
        return haystack.to_owned();
    }
    let haystack_bytes = haystack.as_bytes();
    let needle_bytes = needle.as_bytes();
    if needle_bytes.len() > haystack_bytes.len() {
        return haystack.to_owned();
    }

    let mut output = String::with_capacity(haystack.len());
    let mut cursor = 0usize;
    let mut copy_from = 0usize;
    while cursor + needle_bytes.len() <= haystack_bytes.len() {
        let candidate = &haystack_bytes[cursor..cursor + needle_bytes.len()];
        if candidate.eq_ignore_ascii_case(needle_bytes) {
            output.push_str(&haystack[copy_from..cursor]);
            output.push_str(replacement);
            cursor += needle_bytes.len();
            copy_from = cursor;
        } else {
            cursor += 1;
        }
    }
    output.push_str(&haystack[copy_from..]);
    output
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tag(tag: &str, value: &str) -> TagValue {
        TagValue { tag: tag.to_owned(), value: value.to_owned() }
    }

    fn request(title: &str, content: &str) -> RenderRequest {
        RenderRequest {
            schema_version: 1,
            title_template: title.to_owned(),
            content_template: content.to_owned(),
            tag_values: vec![
                tag("{{FROM}}", "13800000000"),
                tag("{{SMS}}", "验证码\n123456"),
                tag("{{DEVICE_NAME}}", "我的手机"),
            ],
            regex_replace: String::new(),
        }
    }

    #[test]
    fn renders_title_and_content_in_one_request() {
        let response = render_for_send(&request(
            "来自 {{from}} 的短信",
            "{{FROM}}: {{SMS}} ({{device_name}})",
        ));
        assert_eq!(response.status, "ok");
        assert_eq!(response.title.as_deref(), Some("来自 13800000000 的短信"));
        assert_eq!(response.content.as_deref(), Some("13800000000: 验证码\n123456 (我的手机)"));
    }

    #[test]
    fn replacements_follow_request_order() {
        let mut req = request("{{FROM}} / {{SMS}}", "");
        req.tag_values = vec![tag("{{FROM}}", "{{SMS}}"), tag("{{SMS}}", "inner {{FROM}}")];
        let response = render_for_send(&req);
        assert_eq!(response.title.as_deref(), Some("inner {{FROM}} / inner {{FROM}}"));
    }

    #[test]
    fn replaces_duplicate_and_mixed_case_tags() {
        let response = render_for_send(&request("{{from}}|{{FrOm}}", "{{SMS}}{{sms}}"));
        assert_eq!(response.title.as_deref(), Some("13800000000|13800000000"));
        assert_eq!(response.content.as_deref(), Some("验证码\n123456验证码\n123456"));
    }

    #[test]
    fn preserves_unicode_nul_and_untrimmed_whitespace() {
        let mut req = request("  {{FROM}} 😀  ", "{{SMS}}\u{0000}尾\t");
        req.tag_values = vec![tag("{{FROM}}", "号码😀"), tag("{{SMS}}", "消息")];
        let response = render_for_send(&req);
        assert_eq!(response.title.as_deref(), Some("  号码😀 😀  "));
        assert_eq!(response.content.as_deref(), Some("消息\u{0000}尾\t"));
    }

    #[test]
    fn falls_back_for_any_java_regex_path() {
        let mut req = request("{{FROM}}", "{{SMS}}");
        req.regex_replace = "foo===bar".to_owned();
        assert_eq!(render_for_send(&req).status, "fallback");
        assert_eq!(render_for_send(&req).reason, Some("unsupported_regex"));

        let req = request("{{FROM###.*===x}}", "");
        assert_eq!(render_for_send(&req).reason, Some("unsupported_regex"));

        let mut req = request("{{FROM}}", "{{SMS}}");
        req.tag_values[0].value = "generated ### regex marker".to_owned();
        assert_eq!(render_for_send(&req).reason, Some("unsupported_regex"));
    }

    #[test]
    fn rejects_bad_schema_and_non_ascii_tags() {
        let mut req = request("{{FROM}}", "{{SMS}}");
        req.schema_version = 2;
        assert_eq!(render_for_send(&req).reason, Some("unsupported_schema"));

        let mut req = request("{{来源}}", "");
        req.tag_values = vec![tag("{{来源}}", "x")];
        assert_eq!(render_for_send(&req).reason, Some("unsupported_tag"));
        req.tag_values[0].tag.clear();
        assert_eq!(render_for_send(&req).reason, Some("unsupported_tag"));
    }

    #[test]
    fn json_bridge_returns_fixed_fallback_without_echoing_input() {
        let secret = "secret-template-value-{{FROM}}";
        let raw = format!(
            "{{\"schemaVersion\":1,\"titleTemplate\":\"{secret}\",\"contentTemplate\":\"\",\"tagValues\":[],\"regexReplace\":\"\",\"unexpected\":1}}"
        );
        let out = render_for_send_json(&raw);
        assert_eq!(out, "{\"status\":\"fallback\",\"reason\":\"invalid_request\"}");
        assert!(!out.contains(secret));
        assert_eq!(render_for_send_json("not json").contains("invalid_request"), true);
    }

    #[test]
    fn json_bridge_round_trip() {
        let req = request("{{FROM}}", "{{SMS}}");
        let input = serde_json::to_string(&req).unwrap();
        let out = render_for_send_json(&input);
        let value: serde_json::Value = serde_json::from_str(&out).unwrap();
        assert_eq!(value["status"], "ok");
        assert_eq!(value["title"], "13800000000");
        assert_eq!(value["content"], "验证码\n123456");
        assert!(value.get("reason").is_none());
    }
}
