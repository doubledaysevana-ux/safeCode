package com.safecode.auditor.settings;

import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.util.xmlb.XmlSerializerUtil;
import com.safecode.auditor.model.LlmProviderType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 插件全局持久化配置。
 * 注意：API Key 不存于此处，由 CredentialStore 使用 IntelliJ PasswordSafe 加密保存。
 */
@Service(Service.Level.APP)
@State(
        name = "SafeCodeAuditorSettings",
        storages = @Storage("safecode-auditor.xml")
)
public final class SafeCodeSettingsState implements PersistentStateComponent<SafeCodeSettingsState> {

    private LlmProviderType providerType = LlmProviderType.OPENAI_COMPATIBLE;
    private String presetName = "DeepSeek (官方 API)";
    private String baseUrl = "https://api.deepseek.com/v1";
    private String modelName = "deepseek-chat";
    private double temperature = 0.1;
    private int maxTokens = 4096;
    private int timeoutSeconds = 120;
    private String customHeaders = "";

    private boolean enableStaticPreScan = true;
    private boolean skipLowRiskFilesInBatch = true;
    private boolean enableCallChainContext = true;
    private boolean enableHashCache = true;
    private String outputLanguage = "中文";
    private String customAuditRules = "";
    private int maxBatchConcurrency = 2;

    public static SafeCodeSettingsState getInstance() {
        Application app = ApplicationManager.getApplication();
        if (app == null) {
            return new SafeCodeSettingsState();
        }
        SafeCodeSettingsState service = app.getService(SafeCodeSettingsState.class);
        return service != null ? service : new SafeCodeSettingsState();
    }

    @Override
    public @Nullable SafeCodeSettingsState getState() {
        return this;
    }

    @Override
    public void loadState(@NotNull SafeCodeSettingsState state) {
        XmlSerializerUtil.copyBean(state, this);
    }

    public LlmProviderType getProviderType() {
        return providerType == null ? LlmProviderType.OPENAI_COMPATIBLE : providerType;
    }

    public void setProviderType(LlmProviderType providerType) {
        this.providerType = providerType == null ? LlmProviderType.OPENAI_COMPATIBLE : providerType;
    }

    public String getPresetName() {
        return presetName == null ? "" : presetName;
    }

    public void setPresetName(String presetName) {
        this.presetName = presetName == null ? "" : presetName;
    }

    public String getBaseUrl() {
        return baseUrl == null ? "" : baseUrl.trim();
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
    }

    public String getModelName() {
        return modelName == null ? "" : modelName.trim();
    }

    public void setModelName(String modelName) {
        this.modelName = modelName == null ? "" : modelName.trim();
    }

    public double getTemperature() {
        return temperature;
    }

    public void setTemperature(double temperature) {
        this.temperature = Math.max(0.0, Math.min(2.0, temperature));
    }

    public int getMaxTokens() {
        return maxTokens;
    }

    public void setMaxTokens(int maxTokens) {
        this.maxTokens = Math.max(256, maxTokens);
    }

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = Math.max(10, timeoutSeconds);
    }

    public String getCustomHeaders() {
        return customHeaders == null ? "" : customHeaders;
    }

    public void setCustomHeaders(String customHeaders) {
        this.customHeaders = customHeaders == null ? "" : customHeaders;
    }

    public boolean isEnableStaticPreScan() {
        return enableStaticPreScan;
    }

    public void setEnableStaticPreScan(boolean enableStaticPreScan) {
        this.enableStaticPreScan = enableStaticPreScan;
    }

    public boolean isSkipLowRiskFilesInBatch() {
        return skipLowRiskFilesInBatch;
    }

    public void setSkipLowRiskFilesInBatch(boolean skipLowRiskFilesInBatch) {
        this.skipLowRiskFilesInBatch = skipLowRiskFilesInBatch;
    }

    public boolean isEnableCallChainContext() {
        return enableCallChainContext;
    }

    public void setEnableCallChainContext(boolean enableCallChainContext) {
        this.enableCallChainContext = enableCallChainContext;
    }

    public boolean isEnableHashCache() {
        return enableHashCache;
    }

    public void setEnableHashCache(boolean enableHashCache) {
        this.enableHashCache = enableHashCache;
    }

    public String getOutputLanguage() {
        return (outputLanguage == null || outputLanguage.isBlank()) ? "中文" : outputLanguage;
    }

    public void setOutputLanguage(String outputLanguage) {
        this.outputLanguage = (outputLanguage == null || outputLanguage.isBlank()) ? "中文" : outputLanguage;
    }

    public String getCustomAuditRules() {
        return customAuditRules == null ? "" : customAuditRules;
    }

    public void setCustomAuditRules(String customAuditRules) {
        this.customAuditRules = customAuditRules == null ? "" : customAuditRules;
    }

    public int getMaxBatchConcurrency() {
        return Math.max(1, Math.min(6, maxBatchConcurrency));
    }

    public void setMaxBatchConcurrency(int maxBatchConcurrency) {
        this.maxBatchConcurrency = Math.max(1, Math.min(6, maxBatchConcurrency));
    }
}
