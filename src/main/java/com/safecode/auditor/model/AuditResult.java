package com.safecode.auditor.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 单次审计单元返回的完整审计结果。
 */
public class AuditResult {
    private String summary = "";
    private String filePath = "";
    private String modelUsed = "";
    private long durationMs;
    private List<AuditVulnerability> vulnerabilities = new ArrayList<>();

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary == null ? "" : summary;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath == null ? "" : filePath;
    }

    public String getModelUsed() {
        return modelUsed;
    }

    public void setModelUsed(String modelUsed) {
        this.modelUsed = modelUsed == null ? "" : modelUsed;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }

    public List<AuditVulnerability> getVulnerabilities() {
        return vulnerabilities == null ? Collections.emptyList() : vulnerabilities;
    }

    public void setVulnerabilities(List<AuditVulnerability> vulnerabilities) {
        this.vulnerabilities = vulnerabilities == null ? new ArrayList<>() : new ArrayList<>(vulnerabilities);
    }
}
