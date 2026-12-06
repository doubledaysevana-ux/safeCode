package com.safecode.auditor.service;

import com.intellij.notification.Notification;
import com.intellij.notification.NotificationAction;
import com.intellij.notification.NotificationGroupManager;
import com.intellij.notification.NotificationType;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.editor.Document;
import com.intellij.openapi.fileEditor.FileDocumentManager;
import com.intellij.openapi.options.ShowSettingsUtil;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.vfs.VfsUtilCore;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.openapi.vfs.VirtualFileVisitor;
import com.intellij.openapi.wm.ToolWindow;
import com.intellij.openapi.wm.ToolWindowManager;
import com.safecode.auditor.context.CodeContextExtractor;
import com.safecode.auditor.llm.LlmClient;
import com.safecode.auditor.llm.LlmRequestConfig;
import com.safecode.auditor.llm.MultiProviderLlmClient;
import com.safecode.auditor.model.AuditResult;
import com.safecode.auditor.model.CodeAuditUnit;
import com.safecode.auditor.prompt.AuditPromptBuilder;
import com.safecode.auditor.prompt.AuditResponseParser;
import com.safecode.auditor.scanner.StaticRiskPreScanner;
import com.safecode.auditor.settings.SafeCodeSettingsConfigurable;
import com.safecode.auditor.settings.SafeCodeSettingsState;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 后台安全审计任务调度器：负责参数校验、文件收集、静态预筛、上下文提取、大模型调用与进度取消。
 */
public final class AuditTaskRunner {

    private static final long MAX_FILE_BYTES = 200 * 1024L;
    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of(
            "java", "js", "jsx", "mjs", "cjs", "ts", "tsx", "vue",
            "xml", "sql", "jsp", "jspx", "html", "htm", "yml", "yaml", "properties"
    );
    private static final Set<String> IGNORED_DIRS = Set.of(
            "node_modules", ".git", ".idea", "build", "target", "dist", "out", ".gradle", ".mvn", "vendor"
    );

    private AuditTaskRunner() {
    }

    public static void auditSelection(
            Project project,
            VirtualFile file,
            String fullContent,
            int startLine,
            int endLine
    ) {
        if (project == null || file == null) {
            return;
        }
        activateToolWindow(project);
        AuditSessionService session = AuditSessionService.getInstance(project);

        ProgressManager.getInstance().run(new Task.Backgroundable(
                project,
                "SafeCode AI 安全审计: " + file.getName() + " (" + startLine + "-" + endLine + ")",
                true
        ) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                session.setRunning(true, indicator);
                try {
                    LlmRequestConfig config = validateAndLoadConfig(project, session);
                    if (config == null) {
                        return;
                    }
                    SafeCodeSettingsState settings = SafeCodeSettingsState.getInstance();
                    indicator.setIndeterminate(true);
                    indicator.setText("正在提取代码切片与调用链上下文...");

                    CodeAuditUnit unit = CodeContextExtractor.buildSelectionUnit(
                            project, file, fullContent, startLine, endLine, settings
                    );
                    session.appendLog("开始审计选区 " + file.getName() + ":" + startLine + "-" + endLine
                            + "（语言: " + unit.getLanguage()
                            + ", 静态线索: " + unit.getStaticHints().size()
                            + ", 模型: " + config.getModelName() + "）");

                    AuditResult result = executeSingleAudit(unit, config, settings, session, indicator);
                    if (result != null && !indicator.isCanceled()) {
                        session.replaceSelectionFindings(file.getPath(), startLine, endLine, result.getVulnerabilities());
                        notifyCompletion(project, file.getName() + " 选区审计完成", result);
                    }
                } catch (Exception e) {
                    session.appendLog("审计失败：" + e.getMessage());
                    notifyError(project, "安全审计失败", e.getMessage());
                } finally {
                    session.setRunning(false, null);
                }
            }
        });
    }

    public static void auditFiles(Project project, List<VirtualFile> targets) {
        if (project == null || targets == null || targets.isEmpty()) {
            return;
        }
        activateToolWindow(project);
        AuditSessionService session = AuditSessionService.getInstance(project);

        ProgressManager.getInstance().run(new Task.Backgroundable(
                project,
                "SafeCode AI 安全代码审计",
                true
        ) {
            @Override
            public void run(@NotNull ProgressIndicator indicator) {
                session.setRunning(true, indicator);
                try {
                    LlmRequestConfig config = validateAndLoadConfig(project, session);
                    if (config == null) {
                        return;
                    }
                    SafeCodeSettingsState settings = SafeCodeSettingsState.getInstance();
                    List<VirtualFile> filesToAudit = collectSupportedFiles(targets);
                    if (filesToAudit.isEmpty()) {
                        session.appendLog("未在所选路径下发现支持的源码文件（Java/JS/TS/XML/SQL 等）。");
                        notifyInfo(project, "SafeCode 安全审计", "所选路径下未找到支持的源码文件。");
                        return;
                    }

                    boolean batchMode = filesToAudit.size() > 1;
                    session.appendLog("共发现 " + filesToAudit.size() + " 个源码文件，准备使用 ["
                            + config.getProviderType().getDisplayName() + " / " + config.getModelName() + "] 开始审计...");

                    int totalVulns = 0;
                    int auditedCount = 0;
                    int skippedCount = 0;

                    for (int i = 0; i < filesToAudit.size(); i++) {
                        if (indicator.isCanceled()) {
                            session.appendLog("用户已停止审计任务。");
                            break;
                        }
                        VirtualFile vFile = filesToAudit.get(i);
                        indicator.setIndeterminate(false);
                        indicator.setFraction((double) i / filesToAudit.size());
                        indicator.setText("正在审计 (" + (i + 1) + "/" + filesToAudit.size() + "): " + vFile.getName());

                        String content = readFileText(vFile);
                        if (content == null || content.isBlank()) {
                            continue;
                        }

                        String language = CodeContextExtractor.detectLanguage(vFile.getName());
                        if (batchMode && settings.isSkipLowRiskFilesInBatch()) {
                            var preHints = StaticRiskPreScanner.scan(language, content);
                            if (!StaticRiskPreScanner.hasAuditWorthiness(language, content, preHints)) {
                                skippedCount++;
                                session.appendLog("跳过低风险文件（无高危特征/Web入口）：" + vFile.getName());
                                continue;
                            }
                        }

                        CodeAuditUnit unit = CodeContextExtractor.buildFileUnit(project, vFile, content, settings);
                        AuditResult result = executeSingleAudit(unit, config, settings, session, indicator);
                        if (result != null && !indicator.isCanceled()) {
                            auditedCount++;
                            totalVulns += result.getVulnerabilities().size();
                            session.replaceFileFindings(vFile.getPath(), result.getVulnerabilities());
                        }
                    }

                    indicator.setFraction(1.0);
                    String summaryMsg = "审计完成：分析 " + auditedCount + " 个文件"
                            + (skippedCount > 0 ? "（跳过低风险 " + skippedCount + " 个）" : "")
                            + "，本次共发现 " + totalVulns + " 处潜在风险。";
                    session.appendLog(summaryMsg);
                    notifyInfo(project, "SafeCode 安全审计完成", summaryMsg);
                } catch (Exception e) {
                    session.appendLog("审计任务异常中止：" + e.getMessage());
                    notifyError(project, "SafeCode 安全审计失败", e.getMessage());
                } finally {
                    session.setRunning(false, null);
                }
            }
        });
    }

    private static AuditResult executeSingleAudit(
            CodeAuditUnit unit,
            LlmRequestConfig config,
            SafeCodeSettingsState settings,
            AuditSessionService session,
            ProgressIndicator indicator
    ) throws Exception {
        if (settings.isEnableHashCache()) {
            AuditResult cached = session.getCachedResult(unit.getCacheKey());
            if (cached != null) {
                session.appendLog("命中 SHA-256 缓存：" + unit.getFileName()
                        + "（发现 " + cached.getVulnerabilities().size() + " 处，0 ms）");
                return cached;
            }
        }

        if (!unit.getCrossFileContext().isBlank()) {
            session.appendLog("已为 " + unit.getFileName() + " 提取跨文件调用链上下文（"
                    + unit.getCrossFileContext().length() + " 字符）。");
        }

        String systemPrompt = AuditPromptBuilder.buildSystemPrompt(settings);
        String userPrompt = AuditPromptBuilder.buildUserPrompt(unit);

        LlmClient client = new MultiProviderLlmClient();
        long startMs = System.currentTimeMillis();
        String rawResponse = client.chat(config, systemPrompt, userPrompt, indicator::isCanceled);
        long elapsedMs = System.currentTimeMillis() - startMs;

        AuditResult result = AuditResponseParser.parse(rawResponse, unit, config.getModelName(), elapsedMs);
        session.appendLog("模型返回 [" + unit.getFileName() + "]：耗时 " + elapsedMs + " ms，发现 "
                + result.getVulnerabilities().size() + " 处风险。摘要：" + result.getSummary());

        if (settings.isEnableHashCache()) {
            session.putCachedResult(unit.getCacheKey(), result);
        }
        return result;
    }

    private static LlmRequestConfig validateAndLoadConfig(Project project, AuditSessionService session) {
        LlmRequestConfig config = LlmRequestConfig.fromSettings();
        if (config.getBaseUrl().isBlank() || config.getModelName().isBlank()) {
            String msg = "尚未完整配置大模型 Base URL 或模型名称，请先前往设置页配置。";
            session.appendLog(msg);
            notifyConfigRequired(project, msg);
            return null;
        }
        if (config.getProviderType().isRequiresApiKey() && config.getApiKey().isBlank()) {
            String msg = "当前选择的模型协议 [" + config.getProviderType().getDisplayName() + "] 需要填写 API Key。";
            session.appendLog(msg);
            notifyConfigRequired(project, msg);
            return null;
        }
        return config;
    }

    private static List<VirtualFile> collectSupportedFiles(List<VirtualFile> roots) {
        Set<VirtualFile> collected = new LinkedHashSet<>();
        for (VirtualFile root : roots) {
            if (root == null || !root.isValid()) {
                continue;
            }
            VfsUtilCore.visitChildrenRecursively(root, new VirtualFileVisitor<Void>() {
                @Override
                public boolean visitFile(@NotNull VirtualFile file) {
                    if (file.isDirectory()) {
                        return !IGNORED_DIRS.contains(file.getName());
                    }
                    if (isSupportedSourceFile(file)) {
                        collected.add(file);
                    }
                    return true;
                }
            });
        }
        return new ArrayList<>(collected);
    }

    public static boolean isSupportedSourceFile(VirtualFile file) {
        if (file == null || file.isDirectory() || file.getLength() > MAX_FILE_BYTES) {
            return false;
        }
        String ext = file.getExtension();
        return ext != null && SUPPORTED_EXTENSIONS.contains(ext.toLowerCase(Locale.ROOT));
    }

    private static String readFileText(VirtualFile file) {
        return ReadAction.compute(() -> {
            Document doc = FileDocumentManager.getInstance().getDocument(file);
            if (doc != null) {
                return doc.getText();
            }
            try {
                return new String(file.contentsToByteArray(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                return null;
            }
        });
    }

    private static void activateToolWindow(Project project) {
        ApplicationManager.getApplication().invokeLater(() -> {
            if (project.isDisposed()) {
                return;
            }
            ToolWindow tw = ToolWindowManager.getInstance(project).getToolWindow("SafeCode Audit");
            if (tw != null) {
                tw.show(null);
            }
        });
    }

    private static void notifyConfigRequired(Project project, String message) {
        Notification notification = NotificationGroupManager.getInstance()
                .getNotificationGroup("SafeCode Notifications")
                .createNotification("SafeCode 配置提醒", message, NotificationType.WARNING);
        notification.addAction(new NotificationAction("打开模型设置") {
            @Override
            public void actionPerformed(@NotNull AnActionEvent e, @NotNull Notification n) {
                ShowSettingsUtil.getInstance().showSettingsDialog(project, SafeCodeSettingsConfigurable.class);
                n.expire();
            }
        });
        notification.notify(project);
    }

    private static void notifyCompletion(Project project, String title, AuditResult result) {
        int count = result.getVulnerabilities().size();
        NotificationType type = count > 0 ? NotificationType.WARNING : NotificationType.INFORMATION;
        String msg = count > 0
                ? "发现 " + count + " 处潜在安全风险（耗时 " + result.getDurationMs() + " ms）。请在右侧 SafeCode Audit 面板查看详情。"
                : "未发现明确安全漏洞（耗时 " + result.getDurationMs() + " ms）。";
        NotificationGroupManager.getInstance()
                .getNotificationGroup("SafeCode Notifications")
                .createNotification(title, msg, type)
                .notify(project);
    }

    private static void notifyInfo(Project project, String title, String content) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup("SafeCode Notifications")
                .createNotification(title, content, NotificationType.INFORMATION)
                .notify(project);
    }

    private static void notifyError(Project project, String title, String content) {
        NotificationGroupManager.getInstance()
                .getNotificationGroup("SafeCode Notifications")
                .createNotification(title, content == null ? "未知错误" : content, NotificationType.ERROR)
                .notify(project);
    }
}
