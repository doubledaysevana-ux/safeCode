package com.safecode.auditor.prompt;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.safecode.auditor.model.AuditResult;
import com.safecode.auditor.model.AuditVulnerability;
import com.safecode.auditor.model.CodeAuditUnit;
import com.safecode.auditor.model.Severity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 高容错的大模型安全审计响应解析器：
 * - 自动剥离推理模型输出的 &lt;think&gt;...&lt;/think&gt; 标签
 * - 自动从 Markdown ```json 代码块或杂糅自然语言中提取合法 JSON 对象/数组
 * - 自动规范化行号范围与风险等级
 */
public final class AuditResponseParser {

    private static final Pattern THINK_BLOCK_PATTERN = Pattern.compile("(?is)<think>.*?</think>");
    private static final Pattern FENCE_PATTERN = Pattern.compile("(?s)```(?:json)?\\s*([\\[{].*?[\\]}])\\s*```");

    private AuditResponseParser() {
    }

    public static AuditResult parse(String rawResponse, CodeAuditUnit unit, String modelName, long durationMs) {
        AuditResult result = new AuditResult();
        result.setFilePath(unit != null ? unit.getFilePath() : "");
        result.setModelUsed(modelName);
        result.setDurationMs(durationMs);

        if (rawResponse == null || rawResponse.isBlank()) {
            result.setSummary("模型返回内容为空。");
            return result;
        }

        String cleaned = THINK_BLOCK_PATTERN.matcher(rawResponse).replaceAll("").trim();
        String jsonCandidate = extractJsonPayload(cleaned);
        if (jsonCandidate == null) {
            result.setSummary("模型未返回可解析的 JSON 结果，原始输出摘要：" + abbreviate(cleaned));
            return result;
        }

        try {
            JsonElement root = JsonParser.parseString(jsonCandidate);
            List<AuditVulnerability> list = new ArrayList<>();

            if (root.isJsonObject()) {
                JsonObject obj = root.getAsJsonObject();
                result.setSummary(getString(obj, "summary"));
                if (obj.has("vulnerabilities") && obj.get("vulnerabilities").isJsonArray()) {
                    parseArray(obj.getAsJsonArray("vulnerabilities"), unit, list);
                } else if (obj.has("findings") && obj.get("findings").isJsonArray()) {
                    parseArray(obj.getAsJsonArray("findings"), unit, list);
                }
            } else if (root.isJsonArray()) {
                parseArray(root.getAsJsonArray(), unit, list);
                result.setSummary(list.isEmpty() ? "未发现明确安全漏洞" : "共发现 " + list.size() + " 处潜在安全风险");
            }

            result.setVulnerabilities(list);
            if (result.getSummary().isBlank()) {
                result.setSummary(list.isEmpty() ? "未发现明确安全漏洞" : "共发现 " + list.size() + " 处潜在安全风险");
            }
        } catch (Exception e) {
            result.setSummary("JSON 解析失败：" + e.getMessage() + " | 片段：" + abbreviate(jsonCandidate));
        }

        return result;
    }

    private static void parseArray(JsonArray array, CodeAuditUnit unit, List<AuditVulnerability> out) {
        int maxLines = unit != null ? Math.max(1, unit.getTotalLines()) : Integer.MAX_VALUE;
        String filePath = unit != null ? unit.getFilePath() : "";
        String fileName = unit != null ? unit.getFileName() : "";
        String language = unit != null ? unit.getLanguage() : "";

        for (JsonElement el : array) {
            if (!el.isJsonObject()) {
                continue;
            }
            JsonObject item = el.getAsJsonObject();
            AuditVulnerability vuln = new AuditVulnerability();
            vuln.setId(UUID.randomUUID().toString());
            vuln.setFilePath(filePath);
            vuln.setFileName(fileName);
            vuln.setLanguage(language);

            vuln.setTitle(firstNonBlank(getString(item, "title"), getString(item, "name"), "未命名安全风险"));
            vuln.setCategory(firstNonBlank(getString(item, "category"), "Other"));
            vuln.setCwe(getString(item, "cwe"));
            vuln.setSeverity(Severity.fromString(getString(item, "severity")));
            vuln.setConfidence(firstNonBlank(getString(item, "confidence"), "MEDIUM"));

            int start = getInt(item, "startLine", getInt(item, "line", 1));
            int end = getInt(item, "endLine", start);
            start = Math.max(1, Math.min(start, maxLines));
            end = Math.max(start, Math.min(end, maxLines));
            vuln.setStartLine(start);
            vuln.setEndLine(end);

            vuln.setCodeSnippet(getString(item, "codeSnippet"));
            vuln.setSourceToSink(firstNonBlank(getString(item, "sourceToSink"), getString(item, "taintPath")));
            vuln.setDescription(getString(item, "description"));
            vuln.setPocHint(getString(item, "pocHint"));
            vuln.setRecommendation(firstNonBlank(getString(item, "recommendation"), getString(item, "remediation")));
            vuln.setFixedCode(getString(item, "fixedCode"));

            out.add(vuln);
        }
    }

    static String extractJsonPayload(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        Matcher fenceMatcher = FENCE_PATTERN.matcher(text);
        if (fenceMatcher.find()) {
            String inside = fenceMatcher.group(1).trim();
            if (isValidJson(inside)) {
                return inside;
            }
        }
        String balanced = findBalancedJson(text);
        if (balanced != null && isValidJson(balanced)) {
            return balanced;
        }
        return null;
    }

    private static String findBalancedJson(String text) {
        int objStart = text.indexOf('{');
        int arrStart = text.indexOf('[');
        int start;
        char openChar;
        char closeChar;

        if (objStart == -1 && arrStart == -1) {
            return null;
        } else if (objStart != -1 && (arrStart == -1 || objStart < arrStart)) {
            start = objStart;
            openChar = '{';
            closeChar = '}';
        } else {
            start = arrStart;
            openChar = '[';
            closeChar = ']';
        }

        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start; i < text.length(); i++) {
            char c = text.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '\\' && inString) {
                escaped = true;
                continue;
            }
            if (c == '"') {
                inString = !inString;
                continue;
            }
            if (!inString) {
                if (c == openChar) {
                    depth++;
                } else if (c == closeChar) {
                    depth--;
                    if (depth == 0) {
                        return text.substring(start, i + 1);
                    }
                }
            }
        }
        return null;
    }

    private static boolean isValidJson(String candidate) {
        try {
            JsonElement el = JsonParser.parseString(candidate);
            return el.isJsonObject() || el.isJsonArray();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String getString(JsonObject obj, String key) {
        if (obj.has(key) && !obj.get(key).isJsonNull()) {
            JsonElement el = obj.get(key);
            return el.isJsonPrimitive() ? el.getAsString().trim() : el.toString();
        }
        return "";
    }

    private static int getInt(JsonObject obj, String key, int defaultValue) {
        if (obj.has(key) && obj.get(key).isJsonPrimitive()) {
            try {
                return obj.get(key).getAsInt();
            } catch (Exception ignored) {
            }
        }
        return defaultValue;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return "";
    }

    private static String abbreviate(String s) {
        String trimmed = s == null ? "" : s.trim();
        return trimmed.length() > 240 ? trimmed.substring(0, 240) + "..." : trimmed;
    }
}
