package com.safecode.auditor.prompt;

import com.safecode.auditor.model.AuditResult;
import com.safecode.auditor.model.CodeAuditUnit;
import com.safecode.auditor.model.Severity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AuditResponseParserTest {

    @Test
    void parsesReasoningThinkBlockAndMarkdownFenceJson() {
        String llmOutput = """
                <think>
                Let me trace user input from req.query.id to Statement.executeQuery...
                </think>
                Here is the security audit result:
                ```json
                {
                  "summary": "发现 1 处高危 SQL 注入漏洞",
                  "vulnerabilities": [
                    {
                      "title": "JDBC SQL 注入",
                      "category": "Injection",
                      "cwe": "CWE-89",
                      "severity": "CRITICAL",
                      "confidence": "HIGH",
                      "startLine": 12,
                      "endLine": 14,
                      "codeSnippet": "stmt.executeQuery(\\"SELECT * FROM users WHERE name='\\" + name + \\"'\\");",
                      "sourceToSink": "HttpServletRequest.getParameter(name) -> stmt.executeQuery",
                      "description": "直接拼接用户输入到 SQL 语句中",
                      "pocHint": "name=' OR '1'='1",
                      "recommendation": "改用 PreparedStatement 参数化查询",
                      "fixedCode": "PreparedStatement ps = conn.prepareStatement(\\"SELECT * FROM users WHERE name=?\\");\\nps.setString(1, name);"
                    }
                  ]
                }
                ```
                """;

        CodeAuditUnit unit = new CodeAuditUnit();
        unit.setFilePath("src/UserController.java");
        unit.setFileName("UserController.java");
        unit.setLanguage("Java");
        unit.setTotalLines(40);

        AuditResult result = AuditResponseParser.parse(llmOutput, unit, "deepseek-reasoner", 1250L);
        assertEquals("发现 1 处高危 SQL 注入漏洞", result.getSummary());
        assertEquals(1, result.getVulnerabilities().size());
        var vuln = result.getVulnerabilities().get(0);
        assertEquals(Severity.CRITICAL, vuln.getSeverity());
        assertEquals("CWE-89", vuln.getCwe());
        assertEquals(12, vuln.getStartLine());
        assertEquals(14, vuln.getEndLine());
        assertEquals("UserController.java", vuln.getFileName());
        assertFalse(vuln.getFixedCode().isBlank());
    }

    @Test
    void clampsOutOfBoundsLineNumbersAndParsesPlainArray() {
        String raw = """
                [
                  {
                    "title": "DOM XSS",
                    "severity": "高危",
                    "cwe": "CWE-79",
                    "startLine": 999,
                    "endLine": 1005
                  }
                ]
                """;

        CodeAuditUnit unit = new CodeAuditUnit();
        unit.setFilePath("app.js");
        unit.setFileName("app.js");
        unit.setTotalLines(25);

        AuditResult result = AuditResponseParser.parse(raw, unit, "qwen-coder-plus", 500L);
        assertEquals(1, result.getVulnerabilities().size());
        assertEquals(Severity.HIGH, result.getVulnerabilities().get(0).getSeverity());
        assertEquals(25, result.getVulnerabilities().get(0).getStartLine());
        assertEquals(25, result.getVulnerabilities().get(0).getEndLine());
    }
}
