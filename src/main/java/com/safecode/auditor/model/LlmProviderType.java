package com.safecode.auditor.model;

/**
 * 大模型调用协议类型。
 */
public enum LlmProviderType {
    OPENAI_COMPATIBLE("OpenAI 兼容接口 (API Key)", true),
    ANTHROPIC_CLAUDE("Anthropic Claude 原生接口", true),
    GOOGLE_GEMINI("Google Gemini 原生接口", true),
    OLLAMA_LOCAL("Ollama 本地模型 (免 Key / 代码不出域)", false),
    CUSTOM_HTTP("自定义企业网关 (支持自定义 Header)", false);

    private final String displayName;
    private final boolean requiresApiKey;

    LlmProviderType(String displayName, boolean requiresApiKey) {
        this.displayName = displayName;
        this.requiresApiKey = requiresApiKey;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isRequiresApiKey() {
        return requiresApiKey;
    }

    @Override
    public String toString() {
        return displayName;
    }
}
