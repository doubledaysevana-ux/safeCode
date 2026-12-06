package com.safecode.auditor.report;

import com.intellij.openapi.fileChooser.FileChooserFactory;
import com.intellij.openapi.fileChooser.FileSaverDescriptor;
import com.intellij.openapi.fileChooser.FileSaverDialog;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFileWrapper;
import com.safecode.auditor.model.AuditVulnerability;
import com.safecode.auditor.model.Severity;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 安全审计 Markdown 报告生成器与导出工具。
 */
public final class MarkdownReportExporter {

    private MarkdownReportExporter() {
    }

    public static String generateMarkdown(
            String projectName,
            String providerInfo,
            List<AuditVulnerability> findings
    ) {
        List<AuditVulnerability> items = findings == null ? List.of() : findings;
        Map<Severity, Integer> counts = new EnumMap<>(Severity.class);
        for (Severity s : Severity.values()) {
            counts.put(s, 0);
        }
        for (AuditVulnerability v : items) {
            counts.merge(v.getSeverity(), 1, Integer::sum);
        }

        StringBuilder sb = new StringBuilder();
        sb.append("# SafeCode AI 代码安全审计报告\n\n");
        sb.append("- **项目名称**：").append(projectName == null ? "Unknown" : projectName).append("\n");
        sb.append("- **审计模型**：").append(providerInfo == null ? "N/A" : providerInfo).append("\n");
        sb.append("- **生成时间**：").append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))).append("\n");
        sb.append("- **风险总数**：").append(items.size()).append("\n\n");

        sb.append("## 一、漏洞分布统计\n\n");
        sb.append("| 风险等级 | 数量 |\n");
        sb.append("| :--- | :---: |\n");
        for (Severity s : Severity.values()) {
            sb.append("| ").append(s.name()).append(" (").append(s.getDisplayName()).append(") | ")
                    .append(counts.getOrDefault(s, 0)).append(" |\n");
        }
        sb.append("\n");

        sb.append("## 二、漏洞详情清单\n\n");
        if (items.isEmpty()) {
            sb.append("> 未发现有效安全漏洞。\n");
            return sb.toString();
        }

        int index = 1;
        for (AuditVulnerability v : items) {
            String langFence = fenceLanguage(v.getLanguage());
            sb.append("### ").append(index++).append(". [")
                    .append(v.getSeverity().getDisplayName()).append("] ")
                    .append(v.getTitle()).append("\n\n");
            sb.append("- **CWE / 分类**：").append(v.getCwe().isEmpty() ? "N/A" : v.getCwe())
                    .append(" / ").append(v.getCategory().isEmpty() ? "Other" : v.getCategory()).append("\n");
            sb.append("- **代码位置**：`").append(v.getFilePath()).append(":")
                    .append(v.getStartLine()).append("-").append(v.getEndLine()).append("`\n");
            sb.append("- **置信度**：").append(v.getConfidence()).append("\n\n");

            if (!v.getSourceToSink().isBlank()) {
                sb.append("**污点传播链路 (Source -> Sink)**：\n\n")
                        .append("> ").append(v.getSourceToSink().replace("\n", "\n> ")).append("\n\n");
            }
            if (!v.getDescription().isBlank()) {
                sb.append("**成因与风险描述**：\n\n").append(v.getDescription()).append("\n\n");
            }
            if (!v.getPocHint().isBlank()) {
                sb.append("**攻击利用思路 (PoC Hint)**：\n\n").append(v.getPocHint()).append("\n\n");
            }
            if (!v.getCodeSnippet().isBlank()) {
                sb.append("**风险代码片段**：\n\n```").append(langFence).append("\n")
                        .append(v.getCodeSnippet()).append("\n```\n\n");
            }
            if (!v.getRecommendation().isBlank()) {
                sb.append("**修复建议**：\n\n").append(v.getRecommendation()).append("\n\n");
            }
            if (!v.getFixedCode().isBlank()) {
                sb.append("**建议修复代码**：\n\n```").append(langFence).append("\n")
                        .append(v.getFixedCode()).append("\n```\n\n");
            }
            sb.append("---\n\n");
        }
        return sb.toString();
    }

    public static boolean exportWithDialog(
            Project project,
            String providerInfo,
            List<AuditVulnerability> findings
    ) throws IOException {
        FileSaverDescriptor descriptor = new FileSaverDescriptor(
                "导出 SafeCode 安全审计报告",
                "将当前审计发现保存为 Markdown (.md) 报告",
                "md"
        );
        FileSaverDialog dialog = FileChooserFactory.getInstance().createSaveFileDialog(descriptor, project);
        String defaultName = "safecode-audit-report-" +
                LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".md";
        Path baseDir = project.getBasePath() != null ? Path.of(project.getBasePath()) : null;
        VirtualFileWrapper wrapper = dialog.save(baseDir, defaultName);
        if (wrapper == null) {
            return false;
        }
        String md = generateMarkdown(project.getName(), providerInfo, findings);
        Files.writeString(wrapper.getFile().toPath(), md, StandardCharsets.UTF_8);
        return true;
    }

    private static String fenceLanguage(String language) {
        if (language == null) {
            return "";
        }
        String lower = language.toLowerCase(Locale.ROOT);
        if (lower.contains("javascript")) return "javascript";
        if (lower.contains("typescript")) return "typescript";
        if (lower.contains("java")) return "java";
        if (lower.contains("xml")) return "xml";
        if (lower.contains("sql")) return "sql";
        return "";
    }
}
