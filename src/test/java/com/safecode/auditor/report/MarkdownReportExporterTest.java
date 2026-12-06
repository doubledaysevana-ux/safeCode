package com.safecode.auditor.report;

import com.safecode.auditor.model.AuditVulnerability;
import com.safecode.auditor.model.Severity;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkdownReportExporterTest {

    @Test
    void generatesStructuredMarkdownReport() {
        AuditVulnerability v = new AuditVulnerability();
        v.setTitle("MyBatis ${} SQL 注入");
        v.setCwe("CWE-89");
        v.setCategory("Injection");
        v.setSeverity(Severity.CRITICAL);
        v.setConfidence("HIGH");
        v.setFilePath("src/UserMapper.xml");
        v.setFileName("UserMapper.xml");
        v.setLanguage("XML");
        v.setStartLine(14);
        v.setEndLine(16);
        v.setDescription("直接拼接 orderBy 参数");
        v.setRecommendation("使用白名单校验排序字段");

        String md = MarkdownReportExporter.generateMarkdown("demo-app", "DeepSeek / deepseek-chat", List.of(v));
        assertTrue(md.contains("# SafeCode AI 代码安全审计报告"));
        assertTrue(md.contains("demo-app"));
        assertTrue(md.contains("MyBatis ${} SQL 注入"));
        assertTrue(md.contains("CWE-89"));
        assertTrue(md.contains("src/UserMapper.xml:14-16"));
    }
}
