package com.safecode.auditor.annotator;

import com.intellij.lang.annotation.AnnotationBuilder;
import com.intellij.lang.annotation.AnnotationHolder;
import com.intellij.lang.annotation.ExternalAnnotator;
import com.intellij.lang.annotation.HighlightSeverity;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.util.TextRange;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import com.safecode.auditor.model.AuditVulnerability;
import com.safecode.auditor.model.Severity;
import com.safecode.auditor.service.AuditSessionService;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 在编辑器中实时标注 SafeCode 发现的安全漏洞，并提供一键 AI 修复与忽略操作。
 */
public class SafeCodeExternalAnnotator
        extends ExternalAnnotator<SafeCodeExternalAnnotator.InitialInfo, List<AuditVulnerability>> {

    public record InitialInfo(PsiFile psiFile, List<AuditVulnerability> findings) {
    }

    @Override
    public @Nullable InitialInfo collectInformation(@NotNull PsiFile file) {
        return collectInformation(file, null, false);
    }

    @Override
    public @Nullable InitialInfo collectInformation(@NotNull PsiFile file, @NotNull Editor editor, boolean hasErrors) {
        VirtualFile vFile = file.getVirtualFile();
        if (vFile == null) {
            return null;
        }
        AuditSessionService session = AuditSessionService.getInstance(file.getProject());
        List<AuditVulnerability> findings = session.getFindingsForFile(vFile.getPath());
        if (findings.isEmpty()) {
            return null;
        }
        return new InitialInfo(file, findings);
    }

    @Override
    public @Nullable List<AuditVulnerability> doAnnotate(InitialInfo collectedInfo) {
        return collectedInfo == null ? List.of() : collectedInfo.findings();
    }

    @Override
    public void apply(@NotNull PsiFile file, List<AuditVulnerability> annotationResult, @NotNull AnnotationHolder holder) {
        if (annotationResult == null || annotationResult.isEmpty()) {
            return;
        }
        Document doc = PsiDocumentManager.getInstance(file.getProject()).getDocument(file);
        if (doc == null || doc.getLineCount() == 0) {
            return;
        }

        for (AuditVulnerability vuln : annotationResult) {
            int startLineIdx = Math.max(0, Math.min(vuln.getStartLine() - 1, doc.getLineCount() - 1));
            int endLineIdx = Math.max(startLineIdx, Math.min(vuln.getEndLine() - 1, doc.getLineCount() - 1));
            int startOffset = doc.getLineStartOffset(startLineIdx);
            int endOffset = doc.getLineEndOffset(endLineIdx);
            if (endOffset <= startOffset) {
                endOffset = Math.min(doc.getTextLength(), startOffset + 1);
            }
            if (endOffset <= startOffset) {
                continue;
            }

            HighlightSeverity severity = mapSeverity(vuln.getSeverity());
            String summaryMsg = "[SafeCode " + vuln.getSeverity().getDisplayName() + "] "
                    + vuln.getTitle()
                    + (vuln.getCwe().isEmpty() ? "" : " (" + vuln.getCwe() + ")");

            AnnotationBuilder builder = holder.newAnnotation(severity, summaryMsg)
                    .range(new TextRange(startOffset, endOffset))
                    .tooltip(buildHtmlTooltip(vuln));

            if (vuln.getFixedCode() != null && !vuln.getFixedCode().isBlank()) {
                builder = builder.withFix(new ApplyAiFixIntentionAction(vuln));
            }
            builder = builder.withFix(new DismissFindingIntentionAction(vuln));
            builder.create();
        }
    }

    private static HighlightSeverity mapSeverity(Severity severity) {
        return switch (severity) {
            case CRITICAL, HIGH -> HighlightSeverity.ERROR;
            case MEDIUM -> HighlightSeverity.WARNING;
            case LOW, INFO -> HighlightSeverity.WEAK_WARNING;
        };
    }

    private static String buildHtmlTooltip(AuditVulnerability v) {
        StringBuilder sb = new StringBuilder("<html><body style='width:380px'>");
        sb.append("<b>[").append(escapeHtml(v.getSeverity().getDisplayName())).append("] ")
                .append(escapeHtml(v.getTitle())).append("</b>");
        if (!v.getCwe().isEmpty()) {
            sb.append(" <code>").append(escapeHtml(v.getCwe())).append("</code>");
        }
        if (!v.getSourceToSink().isEmpty()) {
            sb.append("<br/><br/><b>污点链路：</b>").append(escapeHtml(v.getSourceToSink()));
        }
        if (!v.getDescription().isEmpty()) {
            sb.append("<br/><br/><b>风险成因：</b>").append(escapeHtml(v.getDescription()));
        }
        if (!v.getRecommendation().isEmpty()) {
            sb.append("<br/><br/><b>修复建议：</b>").append(escapeHtml(v.getRecommendation()));
        }
        sb.append("</body></html>");
        return sb.toString();
    }

    private static String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
