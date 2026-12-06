package com.safecode.auditor.llm;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * 统一大模型调用客户端接口。
 */
public interface LlmClient {

    String chat(
            LlmRequestConfig config,
            String systemPrompt,
            String userPrompt,
            BooleanSupplier isCancelled
    ) throws LlmException;

    String testConnection(LlmRequestConfig config) throws LlmException;

    List<String> fetchAvailableModels(LlmRequestConfig config) throws LlmException;
}
