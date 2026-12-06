package com.safecode.auditor.settings;

import com.intellij.credentialStore.CredentialAttributes;
import com.intellij.credentialStore.CredentialAttributesKt;
import com.intellij.credentialStore.Credentials;
import com.intellij.ide.passwordSafe.PasswordSafe;
import com.intellij.openapi.application.Application;
import com.intellij.openapi.application.ApplicationManager;
import com.safecode.auditor.model.LlmProviderType;

import javax.swing.SwingUtilities;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 基于 IntelliJ PasswordSafe 的 API Key 安全存储工具。
 * 按协议类型分别记忆 Key，且提供异步读写接口以避免阻塞 EDT。
 */
public final class CredentialStore {

    private static final String SERVICE_PREFIX = "SafeCodeAuditor.ApiKey.";
    private static final Map<LlmProviderType, String> FALLBACK_MEMORY_STORE = new ConcurrentHashMap<>();

    private CredentialStore() {
    }

    private static CredentialAttributes attributesFor(LlmProviderType type) {
        LlmProviderType effective = type == null ? LlmProviderType.OPENAI_COMPATIBLE : type;
        String serviceName = CredentialAttributesKt.generateServiceName("SafeCodeAuditor", SERVICE_PREFIX + effective.name());
        return new CredentialAttributes(serviceName, effective.name());
    }

    /**
     * 同步获取 API Key（仅应在后台线程或单测中调用，避免在 Swing EDT 调用）。
     */
    public static String getApiKey(LlmProviderType type) {
        LlmProviderType effective = type == null ? LlmProviderType.OPENAI_COMPATIBLE : type;
        Application app = ApplicationManager.getApplication();
        if (app == null) {
            return FALLBACK_MEMORY_STORE.getOrDefault(effective, "");
        }
        String password = PasswordSafe.getInstance().getPassword(attributesFor(effective));
        return password == null ? "" : password;
    }

    /**
     * 同步保存 API Key（仅应在后台线程或单测中调用）。
     */
    public static void saveApiKey(LlmProviderType type, String apiKey) {
        LlmProviderType effective = type == null ? LlmProviderType.OPENAI_COMPATIBLE : type;
        String sanitized = apiKey == null ? "" : apiKey.trim();
        Application app = ApplicationManager.getApplication();
        if (app == null) {
            if (sanitized.isEmpty()) {
                FALLBACK_MEMORY_STORE.remove(effective);
            } else {
                FALLBACK_MEMORY_STORE.put(effective, sanitized);
            }
            return;
        }
        Credentials credentials = sanitized.isEmpty() ? null : new Credentials(effective.name(), sanitized);
        PasswordSafe.getInstance().set(attributesFor(effective), credentials);
    }

    /**
     * 在后台线程加载 API Key 并通过 EDT 回调更新 UI。
     */
    public static void loadApiKeyAsync(LlmProviderType type, Consumer<String> onLoadedOnEdt) {
        Application app = ApplicationManager.getApplication();
        if (app == null) {
            String key = getApiKey(type);
            SwingUtilities.invokeLater(() -> onLoadedOnEdt.accept(key));
            return;
        }
        app.executeOnPooledThread(() -> {
            String key = getApiKey(type);
            SwingUtilities.invokeLater(() -> onLoadedOnEdt.accept(key));
        });
    }

    /**
     * 在后台线程保存 API Key，避免阻塞 EDT。
     */
    public static void saveApiKeyAsync(LlmProviderType type, String apiKey, Runnable onSavedOnEdt) {
        Application app = ApplicationManager.getApplication();
        if (app == null) {
            saveApiKey(type, apiKey);
            if (onSavedOnEdt != null) {
                SwingUtilities.invokeLater(onSavedOnEdt);
            }
            return;
        }
        app.executeOnPooledThread(() -> {
            saveApiKey(type, apiKey);
            if (onSavedOnEdt != null) {
                SwingUtilities.invokeLater(onSavedOnEdt);
            }
        });
    }
}
