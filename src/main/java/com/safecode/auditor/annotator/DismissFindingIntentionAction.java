package com.safecode.auditor.annotator;

import com.intellij.codeInsight.intention.IntentionAction;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiFile;
import com.intellij.util.IncorrectOperationException;
import com.safecode.auditor.model.AuditVulnerability;
import com.safecode.auditor.service.AuditSessionService;
import org.jetbrains.annotations.NotNull;

/**
 * Alt+Enter 忽略当前误报或已确认的风险提示。
 */
public class DismissFindingIntentionAction implements IntentionAction {

    private final AuditVulnerability vulnerability;

    public DismissFindingIntentionAction(AuditVulnerability vulnerability) {
        this.vulnerability = vulnerability;
    }

    @Override
    public @NotNull String getText() {
        return "SafeCode：忽略此风险提示";
    }

    @Override
    public @NotNull String getFamilyName() {
        return "SafeCode Dismiss Finding";
    }

    @Override
    public boolean isAvailable(@NotNull Project project, Editor editor, PsiFile file) {
        return !vulnerability.isDismissed();
    }

    @Override
    public void invoke(@NotNull Project project, Editor editor, PsiFile file) throws IncorrectOperationException {
        AuditSessionService.getInstance(project).dismissFinding(vulnerability.getId());
    }

    @Override
    public boolean startInWriteAction() {
        return false;
    }
}
