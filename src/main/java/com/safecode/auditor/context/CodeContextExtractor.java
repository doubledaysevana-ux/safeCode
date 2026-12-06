package com.safecode.auditor.context;

import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiManager;
import com.safecode.auditor.model.CodeAuditUnit;
import com.safecode.auditor.model.StaticRiskHint;
import com.safecode.auditor.scanner.StaticRiskPreScanner;
import com.safecode.auditor.settings.SafeCodeSettingsState;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

/**
 * 构建送给大模型的标准化代码单元：带行号代码、选区范围、静态预扫线索与跨文件上下文。
 */
public final class CodeContextExtractor {

    private static final int SELECTION_SURROUNDING_CONTEXT_LINES = 15;

    private CodeContextExtractor() {
    }

    public static String detectLanguage(String fileName) {
        if (fileName == null) {
            return "Other";
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".java")) return "Java";
        if (lower.endsWith(".js") || lower.endsWith(".jsx") || lower.endsWith(".mjs") || lower.endsWith(".cjs")) {
            return "JavaScript";
        }
        if (lower.endsWith(".ts") || lower.endsWith(".tsx")) return "TypeScript";
        if (lower.endsWith(".vue")) return "Vue";
        if (lower.endsWith(".xml")) return "XML";
        if (lower.endsWith(".sql")) return "SQL";
        if (lower.endsWith(".jsp") || lower.endsWith(".jspx")) return "JSP";
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "HTML";
        if (lower.endsWith(".yml") || lower.endsWith(".yaml")) return "YAML";
        if (lower.endsWith(".properties")) return "Properties";
        return "Other";
    }

    public static CodeAuditUnit buildFileUnit(
            Project project,
            VirtualFile file,
            String content,
            SafeCodeSettingsState settings
    ) {
        String[] lines = splitLines(content);
        int totalLines = Math.max(1, lines.length);
        return buildUnit(project, file, content, lines, false, 1, totalLines, settings);
    }

    public static CodeAuditUnit buildSelectionUnit(
            Project project,
            VirtualFile file,
            String fullContent,
            int selectionStartLine,
            int selectionEndLine,
            SafeCodeSettingsState settings
    ) {
        String[] lines = splitLines(fullContent);
        int totalLines = Math.max(1, lines.length);
        int start = Math.max(1, Math.min(selectionStartLine, totalLines));
        int end = Math.max(start, Math.min(selectionEndLine, totalLines));
        return buildUnit(project, file, fullContent, lines, true, start, end, settings);
    }

    private static CodeAuditUnit buildUnit(
            Project project,
            VirtualFile file,
            String fullContent,
            String[] lines,
            boolean selectionMode,
            int startLine,
            int endLine,
            SafeCodeSettingsState settings
    ) {
        CodeAuditUnit unit = new CodeAuditUnit();
        unit.setFilePath(file.getPath());
        unit.setFileName(file.getName());
        String language = detectLanguage(file.getName());
        unit.setLanguage(language);
        unit.setSelectionMode(selectionMode);
        unit.setSelectionStartLine(startLine);
        unit.setSelectionEndLine(endLine);
        unit.setTotalLines(lines.length);
        unit.setRawContent(fullContent);

        if (selectionMode) {
            unit.setNumberedCode(formatSelectionWithContext(lines, startLine, endLine));
        } else {
            unit.setNumberedCode(formatNumberedLines(lines, 1, lines.length));
        }

        if (settings.isEnableStaticPreScan()) {
            List<StaticRiskHint> allHints = StaticRiskPreScanner.scan(language, fullContent);
            if (selectionMode) {
                int ctxStart = Math.max(1, startLine - SELECTION_SURROUNDING_CONTEXT_LINES);
                int ctxEnd = Math.min(lines.length, endLine + SELECTION_SURROUNDING_CONTEXT_LINES);
                allHints = allHints.stream()
                        .filter(h -> h.getLine() >= ctxStart && h.getLine() <= ctxEnd)
                        .toList();
            }
            unit.setStaticHints(allHints);
        }

        if (settings.isEnableCallChainContext() && project != null) {
            String extra = collectEnrichedContext(project, file, language, startLine, endLine);
            unit.setCrossFileContext(extra);
        }

        unit.setCacheKey(computeCacheKey(
                file.getPath(),
                selectionMode ? unit.getNumberedCode() : fullContent,
                settings
        ));
        return unit;
    }

    private static String collectEnrichedContext(
            Project project,
            VirtualFile file,
            String language,
            int startLine,
            int endLine
    ) {
        try {
            return ReadAction.compute(() -> {
                PsiFile psiFile = PsiManager.getInstance(project).findFile(file);
                if (psiFile == null) {
                    return "";
                }
                StringBuilder sb = new StringBuilder();
                for (LanguageContextEnricher enricher : LanguageContextEnricher.EP_NAME.getExtensionList()) {
                    if (enricher.supports(language, psiFile)) {
                        String part = enricher.collectCrossFileContext(project, psiFile, startLine, endLine);
                        if (part != null && !part.isBlank()) {
                            if (!sb.isEmpty()) {
                                sb.append("\n\n");
                            }
                            sb.append(part);
                        }
                    }
                }
                return sb.toString();
            });
        } catch (Exception ignored) {
            return "";
        }
    }

    public static String formatNumberedLines(String[] lines, int startLine, int endLine) {
        StringBuilder sb = new StringBuilder();
        int from = Math.max(1, startLine);
        int to = Math.min(lines.length, endLine);
        for (int i = from; i <= to; i++) {
            sb.append(String.format("%4d | %s%n", i, lines[i - 1]));
        }
        return sb.toString();
    }

    private static String formatSelectionWithContext(String[] lines, int selStart, int selEnd) {
        int ctxStart = Math.max(1, selStart - SELECTION_SURROUNDING_CONTEXT_LINES);
        int ctxEnd = Math.min(lines.length, selEnd + SELECTION_SURROUNDING_CONTEXT_LINES);
        StringBuilder sb = new StringBuilder();
        if (ctxStart < selStart) {
            sb.append("// [Reference Context Before Selection: lines ").append(ctxStart).append("-").append(selStart - 1).append("]\n");
            sb.append(formatNumberedLines(lines, ctxStart, selStart - 1));
        }
        sb.append("// >>> [TARGET SELECTION TO AUDIT: lines ").append(selStart).append("-").append(selEnd).append("] <<<\n");
        sb.append(formatNumberedLines(lines, selStart, selEnd));
        if (ctxEnd > selEnd) {
            sb.append("// [Reference Context After Selection: lines ").append(selEnd + 1).append("-").append(ctxEnd).append("]\n");
            sb.append(formatNumberedLines(lines, selEnd + 1, ctxEnd));
        }
        return sb.toString();
    }

    public static String computeCacheKey(String filePath, String codeSlice, SafeCodeSettingsState settings) {
        String material = filePath + "|" + settings.getProviderType() + "|" + settings.getModelName()
                + "|" + settings.getOutputLanguage() + "|" + settings.getCustomAuditRules()
                + "|" + settings.isEnableCallChainContext() + "|" + codeSlice;
        return sha256(material);
    }

    public static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }

    private static String[] splitLines(String content) {
        if (content == null || content.isEmpty()) {
            return new String[]{""};
        }
        return content.split("\\R", -1);
    }
}
