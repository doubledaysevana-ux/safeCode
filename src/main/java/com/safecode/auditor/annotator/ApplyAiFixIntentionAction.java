package com.safecode.auditor.annotator;

import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.codeInsight.intention.PriorityAction;
import com.intellij.openapi.command.WriteCommandAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiFile;
import com.intellij.util.IncorrectOperationException;
import com.safecode.auditor.model.AuditVulnerability;
import com.safecode.auditor.service.AuditSessionService;
import org.jetbrains.annotations.NotNull;

/**
 * Alt+Enter 快速修复：将 AI 生成的安全修复代码应用到源码对应行范围（保留原有缩进）。
 */
public class ApplyAiFixIntentionAction implements IntentionAction, PriorityAction {

    private final AuditVulnerability vulnerability;

    public ApplyAiFixIntentionAction(AuditVulnerability vulnerability) {
        this.vulnerability = vulnerability;
    }

    @Override
    public @NotNull Priority getPriority() {
        return Priority.HIGH;
    }

    @Override
    public @NotNull String getText() {
        return "SafeCode：应用 AI 安全修复 (" + vulnerability.getTitle() + ")";
    }

    @Override
    public @NotNull String getFamilyName() {
        return "SafeCode AI Security Fix";
    }

    @Override
    public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) {
        return vulnerability.getFixedCode() != null && !vulnerability.getFixedCode().isBlank();
    }

    @Override
    public void invoke(@NotNull Project project, Editor editor, PsiFile file) throws IncorrectOperationException {
        if (editor == null) {
            return;
        }
        applyFix(project, editor.getDocument(), vulnerability);
    }

    public static boolean applyFix(Project project, Document doc, AuditVulnerability vuln) {
        if (project == null || doc == null || vuln == null || vuln.getFixedCode().isBlank()) {
            return false;
        }
        int lineCount = doc.getLineCount();
        if (lineCount == 0) {
            return false;
        }

        int startLineIdx = Math.max(0, Math.min(vuln.getStartLine() - 1, lineCount - 1));
        int endLineIdx = Math.max(startLineIdx, Math.min(vuln.getEndLine() - 1, lineCount - 1));
        int startOffset = doc.getLineStartOffset(startLineIdx);
        int endOffset = doc.getLineEndOffset(endLineIdx);

        String originalLine = doc.getText().substring(startOffset, doc.getLineEndOffset(startLineIdx));
        String baseIndent = leadingWhitespace(originalLine);
        String replacement = normalizeIndentation(vuln.getFixedCode(), baseIndent);

        WriteCommandAction.runWriteCommandAction(project, "Apply SafeCode AI Security Fix", null, () ->
                doc.replaceString(startOffset, endOffset, replacement)
        );
        AuditSessionService.getInstance(project).dismissFinding(vuln.getId());
        AuditSessionService.getInstance(project).appendLog("已应用 AI 修复：" + vuln.getLocationDisplay() + " (" + vuln.getTitle() + ")");
        return true;
    }

    public static boolean applyFixByFilePath(Project project, AuditVulnerability vuln) {
        if (project == null || vuln == null || vuln.getFilePath().isBlank()) {
            return false;
        }
        VirtualFile vFile = LocalFileSystem.getInstance().findFileByPath(vuln.getFilePath());
        if (vFile == null) {
            return false;
        }
        Document doc = FileDocumentManager.getInstance().getDocument(vFile);
        return applyFix(project, doc, vuln);
    }

    private static String leadingWhitespace(String line) {
        int i = 0;
        while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) {
            i++;
        }
        return line.substring(0, i);
    }

    private static String normalizeIndentation(String fixedCode, String baseIndent) {
        String[] lines = fixedCode.replace("\r\n", "\n").split("\n", -1);
        int minIndent = Integer.MAX_VALUE;
        for (String line : lines) {
            if (!line.isBlank()) {
                int count = 0;
                while (count < line.length() && (line.charAt(count) == ' ' || line.charAt(count) == '\t')) {
                    count++;
                }
                minIndent = Math.min(minIndent, count);
            }
        }
        if (minIndent == Integer.MAX_VALUE) {
            minIndent = 0;
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (i > 0) {
                sb.append('\n');
            }
            if (line.isBlank()) {
                continue;
            }
            String stripped = line.length() >= minIndent ? line.substring(minIndent) : line.trim();
            sb.append(baseIndent).append(stripped);
        }
        return sb.toString();
    }

    @Override
    public boolean startInWriteAction() {
        return false;
    }
}
