package com.safecode.auditor.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 送往大模型进行安全审计的标准化代码单元（含源码、行号范围、静态线索与跨文件上下文）。
 */
public class CodeAuditUnit {
    private String filePath = "";
    private String fileName = "";
    private String language = "Other";
    private boolean selectionMode = false;
    private int selectionStartLine = 1;
    private int selectionEndLine = 1;
    private int totalLines = 1;
    private String rawContent = "";
    private String numberedCode = "";
    private String crossFileContext = "";
    private String cacheKey = "";
    private List<StaticRiskHint> staticHints = new ArrayList<>();

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath == null ? "" : filePath;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName == null ? "" : fileName;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language == null ? "Other" : language;
    }

    public boolean isSelectionMode() {
        return selectionMode;
    }

    public void setSelectionMode(boolean selectionMode) {
        this.selectionMode = selectionMode;
    }

    public int getSelectionStartLine() {
        return selectionStartLine;
    }

    public void setSelectionStartLine(int selectionStartLine) {
        this.selectionStartLine = Math.max(1, selectionStartLine);
    }

    public int getSelectionEndLine() {
        return selectionEndLine;
    }

    public void setSelectionEndLine(int selectionEndLine) {
        this.selectionEndLine = Math.max(this.selectionStartLine, selectionEndLine);
    }

    public int getTotalLines() {
        return totalLines;
    }

    public void setTotalLines(int totalLines) {
        this.totalLines = Math.max(1, totalLines);
    }

    public String getRawContent() {
        return rawContent;
    }

    public void setRawContent(String rawContent) {
        this.rawContent = rawContent == null ? "" : rawContent;
    }

    public String getNumberedCode() {
        return numberedCode;
    }

    public void setNumberedCode(String numberedCode) {
        this.numberedCode = numberedCode == null ? "" : numberedCode;
    }

    public String getCrossFileContext() {
        return crossFileContext;
    }

    public void setCrossFileContext(String crossFileContext) {
        this.crossFileContext = crossFileContext == null ? "" : crossFileContext;
    }

    public String getCacheKey() {
        return cacheKey;
    }

    public void setCacheKey(String cacheKey) {
        this.cacheKey = cacheKey == null ? "" : cacheKey;
    }

    public List<StaticRiskHint> getStaticHints() {
        return staticHints;
    }

    public void setStaticHints(List<StaticRiskHint> staticHints) {
        this.staticHints = staticHints == null ? new ArrayList<>() : new ArrayList<>(staticHints);
    }
}
