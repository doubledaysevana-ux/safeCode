package com.safecode.auditor.llm;

import com.safecode.auditor.model.LlmProviderType;
import com.safecode.auditor.settings.CredentialStore;
import com.safecode.auditor.settings.SafeCodeSettingsState;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 单次大模型请求的不可变配置快照。
 */
public final class LlmRequestConfig {

    private final LlmProviderType providerType;
    private final String baseUrl;
    private final String apiKey;
    private final String modelName;
    private final double temperature;
    private final int maxTokens;
    private final int timeoutSeconds;
    private final String customHeadersRaw;

    public LlmRequestConfig(
            LlmProviderType providerType,
            String baseUrl,
            String apiKey,
            String modelName,
            double temperature,
            int maxTokens,
            int timeoutSeconds,
            String customHeadersRaw
    ) {
        this.providerType = providerType == null ? LlmProviderType.OPENAI_COMPATIBLE : providerType;
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.modelName = modelName == null ? "" : modelName.trim();
        this.temperature = Math.max(0.0, Math.min(2.0, temperature));
        this.maxTokens = Math.max(256, maxTokens);
        this.timeoutSeconds = Math.max(10, timeoutSeconds);
        this.customHeadersRaw = customHeadersRaw == null ? "" : customHeadersRaw;
    }

    /**
     * 从当前插件设置和 CredentialStore 构建配置快照（应在后台线程调用以读取 PasswordSafe）。
     */
    public static LlmRequestConfig fromSettings() {
        SafeCodeSettingsState state = SafeCodeSettingsState.getInstance();
        String key = CredentialStore.getApiKey(state.getProviderType());
        return new LlmRequestConfig(
                state.getProviderType(),
                state.getBaseUrl(),
                key,
                state.getModelName(),
                state.getTemperature(),
                state.getMaxTokens(),
                state.getTimeoutSeconds(),
                state.getCustomHeaders()
        );
    }

    public LlmProviderType getProviderType() {
        return providerType;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getModelName() {
        return modelName;
    }

    public double getTemperature() {
        return temperature;
    }

    public int getMaxTokens() {
        return maxTokens;
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public String getCustomHeadersRaw() {
        return customHeadersRaw;
    }

    public Map<String, String> parseCustomHeaders() {
        Map<String, String> map = new LinkedHashMap<>();
        if (customHeadersRaw.isBlank()) {
            return map;
        }
        String[] lines = customHeadersRaw.split("\\R");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int idx = trimmed.indexOf(':');
            if (idx > 0) {
                String name = trimmed.substring(0, idx).trim();
                String value = trimmed.substring(idx + 1).trim();
                if (!name.isEmpty()) {
                    map.put(name, value);
                }
            }
        }
        return map;
    }
}
