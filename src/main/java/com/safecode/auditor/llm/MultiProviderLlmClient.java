package com.safecode.auditor.llm;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.safecode.auditor.model.LlmProviderType;

import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

/**
 * 多协议大模型统一客户端：支持 OpenAI 兼容、Anthropic Claude、Google Gemini、Ollama 本地模型与自定义网关。
 */
public class MultiProviderLlmClient implements LlmClient {

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private final HttpClient httpClient;

    public MultiProviderLlmClient() {
        this(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build());
    }

    public MultiProviderLlmClient(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @Override
    public String chat(
            LlmRequestConfig config,
            String systemPrompt,
            String userPrompt,
            BooleanSupplier isCancelled
    ) throws LlmException {
        validateConfig(config);
        BooleanSupplier cancelCheck = isCancelled == null ? () -> false : isCancelled;

        return switch (config.getProviderType()) {
            case OPENAI_COMPATIBLE, CUSTOM_HTTP -> callOpenAiCompatible(config, systemPrompt, userPrompt, cancelCheck);
            case ANTHROPIC_CLAUDE -> callAnthropic(config, systemPrompt, userPrompt, cancelCheck);
            case GOOGLE_GEMINI -> callGemini(config, systemPrompt, userPrompt, cancelCheck);
            case OLLAMA_LOCAL -> callOllama(config, systemPrompt, userPrompt, cancelCheck);
        };
    }

    @Override
    public String testConnection(LlmRequestConfig config) throws LlmException {
        LlmRequestConfig testConfig = new LlmRequestConfig(
                config.getProviderType(),
                config.getBaseUrl(),
                config.getApiKey(),
                config.getModelName(),
                0.0,
                256,
                Math.min(config.getTimeoutSeconds(), 45),
                config.getCustomHeadersRaw()
        );
        return chat(
                testConfig,
                "You are a connectivity test assistant. Reply briefly with OK.",
                "Reply with OK and your model identity in one short sentence.",
                () -> false
        );
    }

    @Override
    public List<String> fetchAvailableModels(LlmRequestConfig config) throws LlmException {
        if (config == null || config.getBaseUrl().isBlank()) {
            throw new LlmException("请先填写 API Base URL。");
        }
        return switch (config.getProviderType()) {
            case OPENAI_COMPATIBLE, CUSTOM_HTTP -> fetchOpenAiModels(config);
            case GOOGLE_GEMINI -> fetchGeminiModels(config);
            case OLLAMA_LOCAL -> fetchOllamaModels(config);
            case ANTHROPIC_CLAUDE -> List.of(
                    "claude-sonnet-4-20250514",
                    "claude-3-7-sonnet-latest",
                    "claude-3-5-haiku-latest"
            );
        };
    }

    private void validateConfig(LlmRequestConfig config) throws LlmException {
        if (config == null) {
            throw new LlmException("模型配置为空。");
        }
        if (config.getBaseUrl().isBlank()) {
            throw new LlmException("请先配置 API Base URL。");
        }
        if (config.getModelName().isBlank()) {
            throw new LlmException("请先填写或选择模型名称（Model Name）。");
        }
        if (config.getProviderType().isRequiresApiKey() && config.getApiKey().isBlank()) {
            throw new LlmException("当前协议 [" + config.getProviderType().getDisplayName() + "] 需要填写 API Key。");
        }
    }

    private String callOpenAiCompatible(
            LlmRequestConfig config,
            String systemPrompt,
            String userPrompt,
            BooleanSupplier isCancelled
    ) throws LlmException {
        String url = resolveOpenAiEndpoint(config.getBaseUrl(), "chat/completions");

        JsonObject payload = new JsonObject();
        payload.addProperty("model", config.getModelName());
        payload.addProperty("temperature", config.getTemperature());
        payload.addProperty("max_tokens", config.getMaxTokens());

        JsonArray messages = new JsonArray();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            JsonObject sysMsg = new JsonObject();
            sysMsg.addProperty("role", "system");
            sysMsg.addProperty("content", systemPrompt);
            messages.add(sysMsg);
        }
        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", userPrompt);
        messages.add(userMsg);
        payload.add("messages", messages);

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(config.getTimeoutSeconds()))
                .header("Content-Type", "application/json; charset=UTF-8");

        if (!config.getApiKey().isBlank()) {
            reqBuilder.header("Authorization", "Bearer " + config.getApiKey());
        }
        applyCustomHeaders(reqBuilder, config);

        HttpRequest request = reqBuilder
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload), StandardCharsets.UTF_8))
                .build();

        String rawBody = sendWithCancellation(request, config.getTimeoutSeconds(), isCancelled);
        return extractOpenAiContent(rawBody);
    }

    private String callAnthropic(
            LlmRequestConfig config,
            String systemPrompt,
            String userPrompt,
            BooleanSupplier isCancelled
    ) throws LlmException {
        String url = resolveVersionedEndpoint(config.getBaseUrl(), "/v1/messages", "/messages");

        JsonObject payload = new JsonObject();
        payload.addProperty("model", config.getModelName());
        payload.addProperty("max_tokens", config.getMaxTokens());
        payload.addProperty("temperature", config.getTemperature());
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            payload.addProperty("system", systemPrompt);
        }
        JsonArray messages = new JsonArray();
        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", userPrompt);
        messages.add(userMsg);
        payload.add("messages", messages);

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(config.getTimeoutSeconds()))
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("x-api-key", config.getApiKey())
                .header("anthropic-version", "2023-06-01");
        applyCustomHeaders(reqBuilder, config);

        HttpRequest request = reqBuilder
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload), StandardCharsets.UTF_8))
                .build();

        String rawBody = sendWithCancellation(request, config.getTimeoutSeconds(), isCancelled);
        return extractAnthropicContent(rawBody);
    }

    private String callGemini(
            LlmRequestConfig config,
            String systemPrompt,
            String userPrompt,
            BooleanSupplier isCancelled
    ) throws LlmException {
        String base = stripTrailingSlash(config.getBaseUrl());
        String encodedModel = URLEncoder.encode(config.getModelName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        String url = base.endsWith("/v1beta")
                ? base + "/models/" + encodedModel + ":generateContent"
                : base + "/v1beta/models/" + encodedModel + ":generateContent";

        JsonObject payload = new JsonObject();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            JsonObject sysPart = new JsonObject();
            sysPart.addProperty("text", systemPrompt);
            JsonArray sysParts = new JsonArray();
            sysParts.add(sysPart);
            JsonObject sysInst = new JsonObject();
            sysInst.add("parts", sysParts);
            payload.add("systemInstruction", sysInst);
        }

        JsonObject userPart = new JsonObject();
        userPart.addProperty("text", userPrompt);
        JsonArray userParts = new JsonArray();
        userParts.add(userPart);
        JsonObject contentObj = new JsonObject();
        contentObj.addProperty("role", "user");
        contentObj.add("parts", userParts);
        JsonArray contents = new JsonArray();
        contents.add(contentObj);
        payload.add("contents", contents);

        JsonObject genCfg = new JsonObject();
        genCfg.addProperty("temperature", config.getTemperature());
        genCfg.addProperty("maxOutputTokens", config.getMaxTokens());
        payload.add("generationConfig", genCfg);

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(config.getTimeoutSeconds()))
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("x-goog-api-key", config.getApiKey());
        applyCustomHeaders(reqBuilder, config);

        HttpRequest request = reqBuilder
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload), StandardCharsets.UTF_8))
                .build();

        String rawBody = sendWithCancellation(request, config.getTimeoutSeconds(), isCancelled);
        return extractGeminiContent(rawBody);
    }

    private String callOllama(
            LlmRequestConfig config,
            String systemPrompt,
            String userPrompt,
            BooleanSupplier isCancelled
    ) throws LlmException {
        String base = stripTrailingSlash(config.getBaseUrl());
        String url = base.endsWith("/api/chat") ? base : base + "/api/chat";

        JsonObject payload = new JsonObject();
        payload.addProperty("model", config.getModelName());
        payload.addProperty("stream", false);

        JsonObject options = new JsonObject();
        options.addProperty("temperature", config.getTemperature());
        options.addProperty("num_predict", config.getMaxTokens());
        payload.add("options", options);

        JsonArray messages = new JsonArray();
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            JsonObject sysMsg = new JsonObject();
            sysMsg.addProperty("role", "system");
            sysMsg.addProperty("content", systemPrompt);
            messages.add(sysMsg);
        }
        JsonObject userMsg = new JsonObject();
        userMsg.addProperty("role", "user");
        userMsg.addProperty("content", userPrompt);
        messages.add(userMsg);
        payload.add("messages", messages);

        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(config.getTimeoutSeconds()))
                .header("Content-Type", "application/json; charset=UTF-8");
        if (!config.getApiKey().isBlank()) {
            reqBuilder.header("Authorization", "Bearer " + config.getApiKey());
        }
        applyCustomHeaders(reqBuilder, config);

        HttpRequest request = reqBuilder
                .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(payload), StandardCharsets.UTF_8))
                .build();

        String rawBody = sendWithCancellation(request, config.getTimeoutSeconds(), isCancelled);
        return extractOllamaContent(rawBody);
    }

    private List<String> fetchOpenAiModels(LlmRequestConfig config) throws LlmException {
        String url = resolveOpenAiEndpoint(config.getBaseUrl(), "models");
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .GET();
        if (!config.getApiKey().isBlank()) {
            builder.header("Authorization", "Bearer " + config.getApiKey());
        }
        applyCustomHeaders(builder, config);
        String body = sendWithCancellation(builder.build(), 20, () -> false);

        JsonObject root = parseJsonObject(body);
        Set<String> models = new LinkedHashSet<>();
        if (root.has("data") && root.get("data").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("data")) {
                if (el.isJsonObject() && el.getAsJsonObject().has("id")) {
                    models.add(el.getAsJsonObject().get("id").getAsString());
                }
            }
        }
        return new ArrayList<>(models);
    }

    private List<String> fetchGeminiModels(LlmRequestConfig config) throws LlmException {
        String base = stripTrailingSlash(config.getBaseUrl());
        String url = base.endsWith("/v1beta") ? base + "/models" : base + "/v1beta/models";
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("x-goog-api-key", config.getApiKey())
                .GET();
        applyCustomHeaders(builder, config);
        String body = sendWithCancellation(builder.build(), 20, () -> false);

        JsonObject root = parseJsonObject(body);
        Set<String> models = new LinkedHashSet<>();
        if (root.has("models") && root.get("models").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("models")) {
                if (el.isJsonObject() && el.getAsJsonObject().has("name")) {
                    String name = el.getAsJsonObject().get("name").getAsString();
                    if (name.startsWith("models/")) {
                        name = name.substring("models/".length());
                    }
                    models.add(name);
                }
            }
        }
        return new ArrayList<>(models);
    }

    private List<String> fetchOllamaModels(LlmRequestConfig config) throws LlmException {
        String base = stripTrailingSlash(config.getBaseUrl());
        String url = base + "/api/tags";
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .GET();
        applyCustomHeaders(builder, config);
        String body = sendWithCancellation(builder.build(), 15, () -> false);

        JsonObject root = parseJsonObject(body);
        Set<String> models = new LinkedHashSet<>();
        if (root.has("models") && root.get("models").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("models")) {
                if (el.isJsonObject() && el.getAsJsonObject().has("name")) {
                    models.add(el.getAsJsonObject().get("name").getAsString());
                }
            }
        }
        return models.isEmpty() ? Collections.emptyList() : new ArrayList<>(models);
    }

    private String sendWithCancellation(
            HttpRequest request,
            int timeoutSeconds,
            BooleanSupplier isCancelled
    ) throws LlmException {
        CompletableFuture<HttpResponse<String>> future =
                httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds + 5L);

        while (true) {
            if (isCancelled.getAsBoolean()) {
                future.cancel(true);
                throw new LlmException("用户已取消当前安全审计任务。");
            }
            if (System.nanoTime() > deadlineNanos) {
                future.cancel(true);
                throw new LlmException("请求大模型超时（超过 " + timeoutSeconds + " 秒），请增大超时时间或检查网络。");
            }
            try {
                HttpResponse<String> response = future.get(200, TimeUnit.MILLISECONDS);
                int status = response.statusCode();
                String body = response.body() == null ? "" : response.body();
                if (status >= 200 && status < 300) {
                    return body;
                }
                throw buildHttpError(status, body);
            } catch (TimeoutException ignored) {
                // Continue polling for cancellation
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                future.cancel(true);
                throw new LlmException("请求线程被中断。", e);
            } catch (CancellationException e) {
                throw new LlmException("请求已被取消。", e);
            } catch (ExecutionException e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                if (cause instanceof HttpTimeoutException) {
                    throw new LlmException("请求大模型超时（" + timeoutSeconds + " 秒），请检查网络或调大超时配置。", cause);
                }
                if (cause instanceof ConnectException) {
                    throw new LlmException("无法连接到模型服务地址 [" + request.uri() + "]，请确认服务是否启动或代理/Base URL 是否正确。", cause);
                }
                throw new LlmException("调用大模型网络异常：" + cause.getMessage(), cause);
            }
        }
    }

    private LlmException buildHttpError(int status, String body) {
        String detail = extractErrorMessage(body);
        String hint = switch (status) {
            case 401, 403 -> "API Key 无效、已过期或无权访问该模型";
            case 404 -> "Base URL 路径不正确或指定的模型名称不存在";
            case 429 -> "请求频率超限或账户额度已耗尽 (Rate Limit / Quota)";
            case 500, 502, 503, 504 -> "大模型服务端暂时不可用 (HTTP " + status + ")";
            default -> "HTTP 状态码 " + status;
        };
        String message = detail.isEmpty() ? hint : hint + " — " + detail;
        return new LlmException(message, status);
    }

    private String extractErrorMessage(String body) {
        if (body == null || body.isBlank()) {
            return "";
        }
        try {
            JsonElement el = JsonParser.parseString(body);
            if (el.isJsonObject()) {
                JsonObject obj = el.getAsJsonObject();
                if (obj.has("error")) {
                    JsonElement err = obj.get("error");
                    if (err.isJsonObject() && err.getAsJsonObject().has("message")) {
                        return err.getAsJsonObject().get("message").getAsString();
                    }
                    return err.toString();
                }
                if (obj.has("message")) {
                    return obj.get("message").getAsString();
                }
            }
        } catch (Exception ignored) {
            // Fallback to raw snippet
        }
        String trimmed = body.trim();
        return trimmed.length() > 300 ? trimmed.substring(0, 300) + "..." : trimmed;
    }

    private String extractOpenAiContent(String rawBody) throws LlmException {
        JsonObject root = parseJsonObject(rawBody);
        if (root.has("choices") && root.get("choices").isJsonArray()) {
            JsonArray choices = root.getAsJsonArray("choices");
            if (!choices.isEmpty()) {
                JsonObject first = choices.get(0).getAsJsonObject();
                if (first.has("message") && first.get("message").isJsonObject()) {
                    JsonObject msg = first.getAsJsonObject("message");
                    if (msg.has("content") && !msg.get("content").isJsonNull()) {
                        return msg.get("content").getAsString();
                    }
                }
                if (first.has("text") && !first.get("text").isJsonNull()) {
                    return first.get("text").getAsString();
                }
            }
        }
        throw new LlmException("未能从 OpenAI 兼容响应中解析出模型输出：" + abbreviate(rawBody));
    }

    private String extractAnthropicContent(String rawBody) throws LlmException {
        JsonObject root = parseJsonObject(rawBody);
        if (root.has("content") && root.get("content").isJsonArray()) {
            StringBuilder sb = new StringBuilder();
            for (JsonElement el : root.getAsJsonArray("content")) {
                if (el.isJsonObject()) {
                    JsonObject block = el.getAsJsonObject();
                    if ("text".equals(block.has("type") ? block.get("type").getAsString() : "text")
                            && block.has("text")) {
                        if (sb.length() > 0) {
                            sb.append('\n');
                        }
                        sb.append(block.get("text").getAsString());
                    }
                }
            }
            if (sb.length() > 0) {
                return sb.toString();
            }
        }
        throw new LlmException("未能从 Claude 响应中解析出内容：" + abbreviate(rawBody));
    }

    private String extractGeminiContent(String rawBody) throws LlmException {
        JsonObject root = parseJsonObject(rawBody);
        if (root.has("candidates") && root.get("candidates").isJsonArray()) {
            JsonArray candidates = root.getAsJsonArray("candidates");
            if (!candidates.isEmpty()) {
                JsonObject first = candidates.get(0).getAsJsonObject();
                if (first.has("content") && first.get("content").isJsonObject()) {
                    JsonObject content = first.getAsJsonObject("content");
                    if (content.has("parts") && content.get("parts").isJsonArray()) {
                        StringBuilder sb = new StringBuilder();
                        for (JsonElement part : content.getAsJsonArray("parts")) {
                            if (part.isJsonObject() && part.getAsJsonObject().has("text")) {
                                sb.append(part.getAsJsonObject().get("text").getAsString());
                            }
                        }
                        if (sb.length() > 0) {
                            return sb.toString();
                        }
                    }
                }
            }
        }
        throw new LlmException("未能从 Gemini 响应中解析出内容：" + abbreviate(rawBody));
    }

    private String extractOllamaContent(String rawBody) throws LlmException {
        JsonObject root = parseJsonObject(rawBody);
        if (root.has("message") && root.get("message").isJsonObject()) {
            JsonObject msg = root.getAsJsonObject("message");
            if (msg.has("content") && !msg.get("content").isJsonNull()) {
                return msg.get("content").getAsString();
            }
        }
        if (root.has("response") && !root.get("response").isJsonNull()) {
            return root.get("response").getAsString();
        }
        throw new LlmException("未能从 Ollama 响应中解析出内容：" + abbreviate(rawBody));
    }

    private JsonObject parseJsonObject(String rawBody) throws LlmException {
        try {
            JsonElement el = JsonParser.parseString(rawBody);
            if (el.isJsonObject()) {
                return el.getAsJsonObject();
            }
        } catch (Exception e) {
            throw new LlmException("模型响应不是合法 JSON：" + abbreviate(rawBody), e);
        }
        throw new LlmException("模型响应不是 JSON 对象：" + abbreviate(rawBody));
    }

    static String resolveOpenAiEndpoint(String baseUrl, String leafPath) {
        String clean = stripTrailingSlash(baseUrl);
        if (clean.endsWith("/" + leafPath)) {
            return clean;
        }
        if ("chat/completions".equals(leafPath) && clean.endsWith("/chat/completions")) {
            return clean;
        }
        if (clean.matches(".*/v\\d+($|/.*)") || clean.endsWith("/compatible-mode/v1") || clean.endsWith("/v4")) {
            return clean + "/" + leafPath;
        }
        return clean + "/v1/" + leafPath;
    }

    private static String resolveVersionedEndpoint(String baseUrl, String fullSuffix, String shortSuffix) {
        String clean = stripTrailingSlash(baseUrl);
        if (clean.endsWith(fullSuffix)) {
            return clean;
        }
        if (clean.endsWith("/v1")) {
            return clean + shortSuffix;
        }
        return clean + fullSuffix;
    }

    private static String stripTrailingSlash(String url) {
        String s = url == null ? "" : url.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static void applyCustomHeaders(HttpRequest.Builder builder, LlmRequestConfig config) {
        for (Map.Entry<String, String> entry : config.parseCustomHeaders().entrySet()) {
            String key = entry.getKey();
            if (!"Content-Type".equalsIgnoreCase(key) && !"Host".equalsIgnoreCase(key) && !"Content-Length".equalsIgnoreCase(key)) {
                builder.header(key, entry.getValue());
            }
        }
    }

    private static String abbreviate(String s) {
        if (s == null) {
            return "";
        }
        String trimmed = s.trim();
        return trimmed.length() > 260 ? trimmed.substring(0, 260) + "..." : trimmed;
    }
}
