package com.safecode.auditor.action;

import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnAction;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.options.ShowSettingsUtil;
import com.safecode.auditor.settings.SafeCodeSettingsConfigurable;
import org.jetbrains.annotations.NotNull;

/**
 * 快捷打开 SafeCode 大模型与审计策略设置面板。
 */
public class OpenSettingsAction extends AnAction {

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.BGT;
    }

    @Override
    public void actionPerformed(@NotNull AnActionEvent e) {
        ShowSettingsUtil.getInstance().showSettingsDialog(e.getProject(), SafeCodeSettingsConfigurable.class);
    }
}
