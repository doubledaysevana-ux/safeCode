package com.safecode.auditor.context;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiFile;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * JavaScript / TypeScript 跨文件导入上下文提取器：
 * 解析相对路径的 import / require 模块，附带关键导出函数片段以辅助跨文件污点追踪。
 */
public class JavaScriptContextEnricher implements LanguageContextEnricher {

    private static final int MAX_LOCAL_IMPORTS = 4;
    private static final int MAX_LINES_PER_MODULE = 60;

    private static final Pattern IMPORT_PATTERN = Pattern.compile(
            "(?:import\\s+[^;\\n]*?from\\s+['\"](\\.\\.?/[^'\"]+)['\"]|require\\s*\\(\\s*['\"](\\.\\.?/[^'\"]+)['\"]\\s*\\))"
    );

    private static final String[] EXT_CANDIDATES = {"", ".js", ".ts", ".jsx", ".tsx", "/index.js", "/index.ts"};

    @Override
    public boolean supports(String language, PsiFile psiFile) {
        return "JavaScript".equalsIgnoreCase(language)
                || "TypeScript".equalsIgnoreCase(language)
                || "Vue".equalsIgnoreCase(language);
    }

    @Override
    public String collectCrossFileContext(Project project, PsiFile psiFile, int startLine, int endLine) {
        VirtualFile currentFile = psiFile.getVirtualFile();
        if (currentFile == null || currentFile.getParent() == null) {
            return "";
        }
        String text = psiFile.getText();
        if (text == null || text.isBlank()) {
            return "";
        }

        Set<String> importPaths = new LinkedHashSet<>();
        Matcher matcher = IMPORT_PATTERN.matcher(text);
        while (matcher.find() && importPaths.size() < MAX_LOCAL_IMPORTS * 2) {
            String path = matcher.group(1) != null ? matcher.group(1) : matcher.group(2);
            if (path != null && !path.isBlank()) {
                importPaths.add(path.trim());
            }
        }
        if (importPaths.isEmpty()) {
            return "";
        }

        StringBuilder out = new StringBuilder();
        int count = 0;
        VirtualFile baseDir = currentFile.getParent();

        for (String rel : importPaths) {
            if (count >= MAX_LOCAL_IMPORTS) {
                break;
            }
            VirtualFile resolved = resolveRelativeModule(baseDir, rel);
            if (resolved == null || resolved.isDirectory() || resolved.equals(currentFile) || resolved.getLength() > 200_000) {
                continue;
            }
            try {
                String content = new String(resolved.contentsToByteArray(), StandardCharsets.UTF_8);
                String[] lines = content.split("\\R", -1);
                int end = Math.min(lines.length, MAX_LINES_PER_MODULE);
                out.append("### Imported Local Module: ")
                        .append(resolved.getName())
                        .append(" (1-")
                        .append(end)
                        .append(")\n```javascript\n")
                        .append(CodeContextExtractor.formatNumberedLines(lines, 1, end))
                        .append("```\n\n");
                count++;
            } catch (Exception ignored) {
            }
        }
        return out.toString().trim();
    }

    private VirtualFile resolveRelativeModule(VirtualFile baseDir, String relativePath) {
        for (String suffix : EXT_CANDIDATES) {
            VirtualFile found = baseDir.findFileByRelativePath(relativePath + suffix);
            if (found != null && !found.isDirectory()) {
                return found;
            }
        }
        return null;
    }
}
