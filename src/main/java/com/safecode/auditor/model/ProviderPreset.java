package com.safecode.auditor.model;

import java.util.List;
import java.util.Optional;

/**
 * 内置大模型厂商预设，便于用户快速一键配置。
 */
public final class ProviderPreset {

    private final String displayName;
    private final LlmProviderType providerType;
    private final String defaultBaseUrl;
    private final List<String> suggestedModels;
    private final boolean requiresApiKey;

    public ProviderPreset(
            String displayName,
            LlmProviderType providerType,
            String defaultBaseUrl,
            List<String> suggestedModels,
            boolean requiresApiKey
    ) {
        this.displayName = displayName;
        this.providerType = providerType;
        this.defaultBaseUrl = defaultBaseUrl;
        this.suggestedModels = List.copyOf(suggestedModels);
        this.requiresApiKey = requiresApiKey;
    }

    public String getDisplayName() {
        return displayName;
    }

    public LlmProviderType getProviderType() {
        return providerType;
    }

    public String getDefaultBaseUrl() {
        return defaultBaseUrl;
    }

    public List<String> getSuggestedModels() {
        return suggestedModels;
    }

    public boolean isRequiresApiKey() {
        return requiresApiKey;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static List<ProviderPreset> all() {
        return List.of(
                new ProviderPreset(
                        "DeepSeek (官方 API)",
                        LlmProviderType.OPENAI_COMPATIBLE,
                        "https://api.deepseek.com/v1",
                        List.of("deepseek-chat", "deepseek-reasoner"),
                        true
                ),
                new ProviderPreset(
                        "通义千问 Qwen (阿里云百炼)",
                        LlmProviderType.OPENAI_COMPATIBLE,
                        "https://dashscope.aliyuncs.com/compatible-mode/v1",
                        List.of("qwen-coder-plus", "qwen-max", "qwen-plus"),
                        true
                ),
                new ProviderPreset(
                        "OpenAI (官方 API)",
                        LlmProviderType.OPENAI_COMPATIBLE,
                        "https://api.openai.com/v1",
                        List.of("gpt-4o", "gpt-4.1", "o3-mini"),
                        true
                ),
                new ProviderPreset(
                        "硅基流动 SiliconFlow",
                        LlmProviderType.OPENAI_COMPATIBLE,
                        "https://api.siliconflow.cn/v1",
                        List.of("Qwen/Qwen2.5-Coder-32B-Instruct", "deepseek-ai/DeepSeek-V3"),
                        true
                ),
                new ProviderPreset(
                        "智谱 GLM",
                        LlmProviderType.OPENAI_COMPATIBLE,
                        "https://open.bigmodel.cn/api/paas/v4",
                        List.of("glm-4-plus", "glm-4-flash"),
                        true
                ),
                new ProviderPreset(
                        "Moonshot / Kimi",
                        LlmProviderType.OPENAI_COMPATIBLE,
                        "https://api.moonshot.cn/v1",
                        List.of("moonshot-v1-32k"),
                        true
                ),
                new ProviderPreset(
                        "Anthropic Claude",
                        LlmProviderType.ANTHROPIC_CLAUDE,
                        "https://api.anthropic.com",
                        List.of("claude-sonnet-4-20250514", "claude-3-7-sonnet-latest"),
                        true
                ),
                new ProviderPreset(
                        "Google Gemini",
                        LlmProviderType.GOOGLE_GEMINI,
                        "https://generativelanguage.googleapis.com",
                        List.of("gemini-2.5-pro", "gemini-2.5-flash"),
                        true
                ),
                new ProviderPreset(
                        "Ollama 本地服务",
                        LlmProviderType.OLLAMA_LOCAL,
                        "http://localhost:11434",
                        List.of("qwen2.5-coder:14b", "deepseek-r1:14b", "llama3.1:8b"),
                        false
                ),
                new ProviderPreset(
                        "企业自定义网关 / OneAPI",
                        LlmProviderType.CUSTOM_HTTP,
                        "http://localhost:8000/v1",
                        List.of("custom-security-model"),
                        false
                )
        );
    }

    public static Optional<ProviderPreset> findByName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        return all().stream()
                .filter(p -> p.getDisplayName().equals(name))
                .findFirst();
    }
}
