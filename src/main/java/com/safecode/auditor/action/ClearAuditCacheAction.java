package com.safecode.auditor.action;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.project.Project;
import com.safecode.auditor.service.AuditSessionService;
import org.jetbrains.annotations.NotNull;

/**
 * 清空当前项目的审计结果与 SHA-256 缓存。
 */
public class ClearAuditCacheAction extends AnAction {

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    @Override
    public void update(@NotNull AnActionEvent e) {
        e.getPresentation().setEnabledAndVisible(e.getProject() != null);
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        Project project = e.getProject();
        if (project != null) {
            AuditSessionService.getInstance(project).clearAll();
        }
    }
}
