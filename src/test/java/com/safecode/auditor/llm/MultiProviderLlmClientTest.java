package com.safecode.auditor.llm;

import com.safecode.auditor.model.LlmProviderType;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MultiProviderLlmClientTest {

    private HttpServer server;
    private String baseUrl;
    private final AtomicReference<String> lastPath = new AtomicReference<>("");
    private final AtomicReference<String> lastAuthHeader = new AtomicReference<>("");
    private final AtomicReference<String> lastCustomHeader = new AtomicReference<>("");

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        baseUrl = "http://127.0.0.1:" + port;

        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            lastPath.set(path);
            lastAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            lastCustomHeader.set(exchange.getRequestHeaders().getFirst("X-Tenant-Token"));

            byte[] respBytes;
            int status = 200;
            if (path.endsWith("/chat/completions")) {
                respBytes = """
                        {"choices":[{"message":{"content":"{\\"summary\\":\\"ok\\",\\"vulnerabilities\\":[]}"}}]}
                        """.getBytes(StandardCharsets.UTF_8);
            } else if (path.endsWith("/v1/models")) {
                respBytes = """
                        {"data":[{"id":"deepseek-chat"},{"id":"deepseek-reasoner"}]}
                        """.getBytes(StandardCharsets.UTF_8);
            } else if (path.endsWith("/v1/messages")) {
                respBytes = """
                        {"content":[{"type":"text","text":"claude-ok"}]}
                        """.getBytes(StandardCharsets.UTF_8);
            } else if (path.contains(":generateContent")) {
                respBytes = """
                        {"candidates":[{"content":{"parts":[{"text":"gemini-ok"}]}}]}
                        """.getBytes(StandardCharsets.UTF_8);
            } else if (path.endsWith("/api/chat")) {
                respBytes = """
                        {"message":{"content":"ollama-ok"}}
                        """.getBytes(StandardCharsets.UTF_8);
            } else if (path.endsWith("/api/tags")) {
                respBytes = """
                        {"models":[{"name":"qwen2.5-coder:14b"}]}
                        """.getBytes(StandardCharsets.UTF_8);
            } else {
                status = 401;
                respBytes = "{\"error\":{\"message\":\"unauthorized\"}}".getBytes(StandardCharsets.UTF_8);
            }

            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void supportsOpenAiCompatibleChatAndModelListingAndCustomHeaders() throws LlmException {
        MultiProviderLlmClient client = new MultiProviderLlmClient();
        LlmRequestConfig config = new LlmRequestConfig(
                LlmProviderType.OPENAI_COMPATIBLE,
                baseUrl + "/v1",
                "sk-test-123",
                "deepseek-chat",
                0.1,
                1024,
                15,
                "X-Tenant-Token: sec-999"
        );

        String reply = client.chat(config, "sys", "user", () -> false);
        assertTrue(reply.contains("vulnerabilities"));
        assertEquals("/v1/chat/completions", lastPath.get());
        assertEquals("Bearer sk-test-123", lastAuthHeader.get());
        assertEquals("sec-999", lastCustomHeader.get());

        List<String> models = client.fetchAvailableModels(config);
        assertEquals(List.of("deepseek-chat", "deepseek-reasoner"), models);
    }

    @Test
    void supportsClaudeGeminiAndOllamaProtocols() throws LlmException {
        MultiProviderLlmClient client = new MultiProviderLlmClient();

        String claudeReply = client.chat(new LlmRequestConfig(
                LlmProviderType.ANTHROPIC_CLAUDE, baseUrl, "ant-key", "claude-sonnet-4-20250514", 0.1, 512, 15, ""
        ), "sys", "user", () -> false);
        assertEquals("claude-ok", claudeReply);

        String geminiReply = client.chat(new LlmRequestConfig(
                LlmProviderType.GOOGLE_GEMINI, baseUrl, "gem-key", "gemini-2.5-pro", 0.1, 512, 15, ""
        ), "sys", "user", () -> false);
        assertEquals("gemini-ok", geminiReply);

        LlmRequestConfig ollamaCfg = new LlmRequestConfig(
                LlmProviderType.OLLAMA_LOCAL, baseUrl, "", "qwen2.5-coder:14b", 0.1, 512, 15, ""
        );
        assertEquals("ollama-ok", client.chat(ollamaCfg, "sys", "user", () -> false));
        assertEquals(List.of("qwen2.5-coder:14b"), client.fetchAvailableModels(ollamaCfg));
    }

    @Test
    void rejectsMissingApiKeyWhenRequired() {
        MultiProviderLlmClient client = new MultiProviderLlmClient();
        LlmRequestConfig badConfig = new LlmRequestConfig(
                LlmProviderType.OPENAI_COMPATIBLE, baseUrl + "/v1", "", "gpt-4o", 0.1, 512, 15, ""
        );
        assertThrows(LlmException.class, () -> client.chat(badConfig, "sys", "user", () -> false));
    }
}
