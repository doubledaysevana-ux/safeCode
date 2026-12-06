package com.safecode.auditor.prompt;

import com.safecode.auditor.model.CodeAuditUnit;
import com.safecode.auditor.model.StaticRiskHint;
import com.safecode.auditor.settings.SafeCodeSettingsState;

import java.util.List;

/**
 * 安全审计 Prompt 构建器：
 * 结合 Source -> Sanitizer -> Sink 污点分析与业务越权/竞态语义分析，并强制返回结构化 JSON。
 */
public final class AuditPromptBuilder {

    private AuditPromptBuilder() {
    }

    public static String buildSystemPrompt(SafeCodeSettingsState settings) {
        String outputLang = settings != null ? settings.getOutputLanguage() : "中文";
        String customRules = settings != null ? settings.getCustomAuditRules().trim() : "";

        StringBuilder sb = new StringBuilder();
        sb.append("You are an elite Application Security Engineer and Code Auditor specializing in Java (Spring Boot, Servlet, JDBC, MyBatis, Jackson/Fastjson, SpEL) and JavaScript/TypeScript (Browser DOM, React, Vue, Node.js, Express, MongoDB).\n\n");
        sb.append("Audit Methodology (MUST FOLLOW):\n");
        sb.append("1. Perform strict taint-flow analysis: trace Source (external/untrusted input: HTTP params, headers, cookies, body, path vars, file uploads, URL/hash/postMessage) -> Sanitizer (prepared statements, allowlists, escaping, auth checks, canonical path verification) -> Sink (SQL/NoSQL, OS command, deserialization, XXE, SSRF, file I/O, XSS, eval/SpEL, redirect).\n");
        sb.append("2. Perform semantic business-logic & access-control auditing:\n");
        sb.append("   - Horizontal IDOR (CWE-639): querying/modifying/deleting by user-supplied ID without verifying ownership against current authenticated user.\n");
        sb.append("   - Missing AuthZ (CWE-862): sensitive admin/write endpoints missing authentication or authorization annotations/middlewares.\n");
        sb.append("   - Race condition / TOCTOU (CWE-362): check-then-act on balance, inventory, coupon without DB lock/atomic update.\n");
        sb.append("   - Price/quantity tampering (CWE-190): trusting client-supplied unit prices/totals or negative quantities.\n");
        sb.append("   - JWT/Crypto flaws (CWE-347/327/798): jwt.decode without verify, weak MD5/SHA1/DES/ECB, Math.random()/java.util.Random for security tokens, hardcoded secrets.\n");
        sb.append("3. Suppress false positives: If static hints are provided, verify whether the input is actually user-controllable and unsanitized. Do NOT report mitigated code.\n");
        sb.append("4. Line number accuracy: Every line in the target code has a 1-based line number prefix `NNN | `. Use these EXACT line numbers for `startLine` and `endLine`.\n");
        sb.append("5. Output language: Write `summary`, `title`, `category`, `description`, `pocHint`, and `recommendation` in ").append(outputLang).append(".\n");

        if (!customRules.isEmpty()) {
            sb.append("\nAdditional Project Security Rules:\n").append(customRules).append("\n");
        }

        sb.append("\nOutput Format (STRICT):\n");
        sb.append("Return ONLY a valid JSON object (no markdown commentary outside JSON) matching this exact schema:\n");
        sb.append("""
                {
                  "summary": "Overall security assessment of the audited code",
                  "vulnerabilities": [
                    {
                      "title": "Short clear vulnerability title",
                      "category": "Injection | AuthZ | XSS | SSRF | Deserialization | File | Crypto | BusinessLogic | Other",
                      "cwe": "CWE-89",
                      "severity": "CRITICAL | HIGH | MEDIUM | LOW | INFO",
                      "confidence": "HIGH | MEDIUM | LOW",
                      "startLine": 42,
                      "endLine": 45,
                      "codeSnippet": "Exact vulnerable code lines without line number prefixes",
                      "sourceToSink": "Source -> propagation -> Sink explanation",
                      "description": "Why this is vulnerable and potential impact",
                      "pocHint": "Brief conceptual attack payload or reproduction scenario",
                      "recommendation": "Actionable remediation guidance",
                      "fixedCode": "Secure replacement code snippet for lines startLine..endLine"
                    }
                  ]
                }
                """);
        sb.append("If no vulnerabilities are found, return {\"summary\": \"未发现明确安全漏洞\", \"vulnerabilities\": []}.");
        return sb.toString();
    }

    public static String buildUserPrompt(CodeAuditUnit unit) {
        StringBuilder sb = new StringBuilder();
        sb.append("### Target File Metadata\n");
        sb.append("- File Name: ").append(unit.getFileName()).append("\n");
        sb.append("- File Path: ").append(unit.getFilePath()).append("\n");
        sb.append("- Language: ").append(unit.getLanguage()).append("\n");
        if (unit.isSelectionMode()) {
            sb.append("- Audit Scope: FOCUS ON SELECTED LINES ")
                    .append(unit.getSelectionStartLine())
                    .append(" to ")
                    .append(unit.getSelectionEndLine())
                    .append(" (surrounding lines are reference context only; report findings within or directly triggered by the selected lines).\n");
        } else {
            sb.append("- Audit Scope: Full file (lines 1 to ").append(unit.getTotalLines()).append(").\n");
        }

        List<StaticRiskHint> hints = unit.getStaticHints();
        if (hints != null && !hints.isEmpty()) {
            sb.append("\n### Static Pre-Scan Risk Hints (Verify whether exploitable or mitigated)\n");
            for (StaticRiskHint hint : hints) {
                sb.append("- ").append(hint).append("\n");
            }
        }

        if (unit.getCrossFileContext() != null && !unit.getCrossFileContext().isBlank()) {
            sb.append("\n### Cross-File Call Chain / Related Context (For taint tracing only; report line numbers from Target Source Code below)\n");
            sb.append(unit.getCrossFileContext()).append("\n");
        }

        sb.append("\n### Target Source Code (with 1-based line numbers)\n");
        sb.append("```").append(unit.getLanguage().toLowerCase()).append("\n");
        sb.append(unit.getNumberedCode());
        if (!unit.getNumberedCode().endsWith("\n")) {
            sb.append("\n");
        }
        sb.append("```\n");
        return sb.toString();
    }
}
