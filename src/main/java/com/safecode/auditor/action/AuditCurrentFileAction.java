package com.safecode.auditor.action;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.CommonDataKeys;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VirtualFile;
import com.safecode.auditor.service.AuditTaskRunner;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 对当前编辑器打开的文件执行 AI 安全审计。
 */
public class AuditCurrentFileAction extends AnAction {

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    @Override
    public void update(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        VirtualFile file = resolveTargetFile(e);
        e.getPresentation().setEnabledAndVisible(project != null && file != null && !file.isDirectory());
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        VirtualFile file = resolveTargetFile(e);
        if (project == null || file == null || file.isDirectory()) {
            return;
        }
        AuditTaskRunner.auditFiles(project, List.of(file));
    }

    private static VirtualFile resolveTargetFile(AnActionEvent e) {
        VirtualFile file = e.getData(CommonDataKeys.VIRTUAL_FILE);
        if (file != null) {
            return file;
        }
        Project project = e.getProject();
        if (project == null) {
            return null;
        }
        VirtualFile[] selected = FileEditorManager.getInstance(project).getSelectedFiles();
        return selected.length > 0 ? selected[0] : null;
    }
}
