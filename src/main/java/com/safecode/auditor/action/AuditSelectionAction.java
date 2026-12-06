package com.safecode.auditor.action;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.editor.Editor;
import com.intellij.openapi.editor.SelectionModel;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.safecode.auditor.service.AuditTaskRunner;
import org.jetbrains.annotations.NotNull;

/**
 * 右键菜单：对编辑器中选中的代码片段执行 AI 安全审计。
 */
public class AuditSelectionAction extends AnAction {

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    @Override
    public void update(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        Editor editor = e.getData(CommonDataKeys.EDITOR);
        VirtualFile file = e.getData(CommonDataKeys.VIRTUAL_FILE);
        boolean enabled = project != null && editor != null && file != null
                && editor.getSelectionModel().hasSelection();
        e.getPresentation().setEnabledAndVisible(enabled);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        Editor editor = e.getData(CommonDataKeys.EDITOR);
        VirtualFile file = e.getData(CommonDataKeys.VIRTUAL_FILE);
        if (project == null || editor == null || file == null) {
            return;
        }
        SelectionModel selection = editor.getSelectionModel();
        if (!selection.hasSelection()) {
            return;
        }
        Document doc = editor.getDocument();
        int startLine = doc.getLineNumber(selection.getSelectionStart()) + 1;
        int endOffset = Math.max(selection.getSelectionStart(), selection.getSelectionEnd() - 1);
        int endLine = doc.getLineNumber(endOffset) + 1;

        AuditTaskRunner.auditSelection(project, file, doc.getText(), startLine, endLine);
    }
}
