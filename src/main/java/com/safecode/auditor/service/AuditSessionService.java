package com.safecode.auditor.service;

import com.intellij.codeInsight.daemon.DaemonCodeAnalyzer;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.project.Project;
import com.safecode.auditor.model.AuditResult;
import com.safecode.auditor.model.AuditVulnerability;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 项目级安全审计状态中心：管理漏洞结果、SHA-256 缓存、运行日志与编辑器高亮刷新。
 */
@Service(Service.Level.PROJECT)
public final class AuditSessionService {

    public interface AuditListener {
        void onFindingsUpdated();

        void onLogAppended(String line);

        void onRunningStateChanged(boolean running);
    }

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Project project;
    private final CopyOnWriteArrayList<AuditVulnerability> findings = new CopyOnWriteArrayList<>();
    private final ConcurrentHashMap<String, AuditResult> resultCache = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<String> logs = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<AuditListener> listeners = new CopyOnWriteArrayList<>();
    private final AtomicReference<ProgressIndicator> activeIndicator = new AtomicReference<>();
    private volatile boolean running = false;

    public AuditSessionService(Project project) {
        this.project = project;
    }

    public static AuditSessionService getInstance(Project project) {
        return project.getService(AuditSessionService.class);
    }

    public void addListener(AuditListener listener) {
        listeners.addIfAbsent(listener);
    }

    public void removeListener(AuditListener listener) {
        listeners.remove(listener);
    }

    public List<AuditVulnerability> getFindings() {
        return getFindings(false);
    }

    public List<AuditVulnerability> getFindings(boolean includeDismissed) {
        List<AuditVulnerability> list = new ArrayList<>();
        for (AuditVulnerability v : findings) {
            if (includeDismissed || !v.isDismissed()) {
                list.add(v);
            }
        }
        list.sort(Comparator
                .comparingInt((AuditVulnerability v) -> v.getSeverity().getWeight()).reversed()
                .thenComparing(AuditVulnerability::getFileName)
                .thenComparingInt(AuditVulnerability::getStartLine));
        return list;
    }

    public List<AuditVulnerability> getFindingsForFile(String filePath) {
        if (filePath == null) {
            return List.of();
        }
        List<AuditVulnerability> list = new ArrayList<>();
        for (AuditVulnerability v : findings) {
            if (!v.isDismissed() && filePath.equals(v.getFilePath())) {
                list.add(v);
            }
        }
        return list;
    }

    public void replaceFileFindings(String filePath, List<AuditVulnerability> newFindings) {
        findings.removeIf(v -> filePath.equals(v.getFilePath()));
        if (newFindings != null && !newFindings.isEmpty()) {
            findings.addAll(newFindings);
        }
        notifyFindingsUpdated();
        restartDaemonAnalyzer();
    }

    public void replaceSelectionFindings(String filePath, int selStart, int selEnd, List<AuditVulnerability> newFindings) {
        findings.removeIf(v -> filePath.equals(v.getFilePath())
                && v.getStartLine() >= selStart
                && v.getStartLine() <= selEnd);
        if (newFindings != null && !newFindings.isEmpty()) {
            findings.addAll(newFindings);
        }
        notifyFindingsUpdated();
        restartDaemonAnalyzer();
    }

    public void dismissFinding(String id) {
        if (id == null) {
            return;
        }
        for (AuditVulnerability v : findings) {
            if (id.equals(v.getId())) {
                v.setDismissed(true);
            }
        }
        notifyFindingsUpdated();
        restartDaemonAnalyzer();
    }

    public void clearAll() {
        findings.clear();
        resultCache.clear();
        logs.clear();
        notifyFindingsUpdated();
        appendLog("已清空历史审计结果与缓存。");
        restartDaemonAnalyzer();
    }

    public AuditResult getCachedResult(String cacheKey) {
        return cacheKey == null ? null : resultCache.get(cacheKey);
    }

    public void putCachedResult(String cacheKey, AuditResult result) {
        if (cacheKey != null && result != null) {
            resultCache.put(cacheKey, result);
        }
    }

    public void appendLog(String message) {
        String entry = "[" + LocalTime.now().format(TIME_FMT) + "] " + message;
        logs.add(entry);
        if (logs.size() > 500) {
            logs.remove(0);
        }
        for (AuditListener listener : listeners) {
            listener.onLogAppended(entry);
        }
    }

    public List<String> getLogs() {
        return new ArrayList<>(logs);
    }

    public boolean isRunning() {
        return running;
    }

    public void setRunning(boolean running, ProgressIndicator indicator) {
        this.running = running;
        this.activeIndicator.set(running ? indicator : null);
        for (AuditListener listener : listeners) {
            listener.onRunningStateChanged(running);
        }
    }

    public void cancelRunningTask() {
        ProgressIndicator indicator = activeIndicator.get();
        if (indicator != null && !indicator.isCanceled()) {
            indicator.cancel();
            appendLog("已发送任务停止信号...");
        }
    }

    public void notifyFindingsUpdated() {
        for (AuditListener listener : listeners) {
            listener.onFindingsUpdated();
        }
    }

    private void restartDaemonAnalyzer() {
        if (project == null || project.isDisposed()) {
            return;
        }
        ApplicationManager.getApplication().invokeLater(() -> {
            if (!project.isDisposed()) {
                DaemonCodeAnalyzer.getInstance(project).restart();
            }
        });
    }
}
