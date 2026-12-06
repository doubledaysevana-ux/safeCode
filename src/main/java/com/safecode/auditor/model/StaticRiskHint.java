package com.safecode.auditor.model;

/**
 * 静态高危特征预扫描命中线索，作为大模型污点分析的重点提示。
 */
public class StaticRiskHint {
    private int line;
    private String ruleId;
    private String cwe;
    private String description;
    private String matchedLine;

    public StaticRiskHint() {
    }

    public StaticRiskHint(int line, String ruleId, String cwe, String description, String matchedLine) {
        this.line = line;
        this.ruleId = ruleId;
        this.cwe = cwe;
        this.description = description;
        this.matchedLine = matchedLine == null ? "" : matchedLine.trim();
    }

    public int getLine() {
        return line;
    }

    public void setLine(int line) {
        this.line = line;
    }

    public String getRuleId() {
        return ruleId;
    }

    public void setRuleId(String ruleId) {
        this.ruleId = ruleId;
    }

    public String getCwe() {
        return cwe;
    }

    public void setCwe(String cwe) {
        this.cwe = cwe;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getMatchedLine() {
        return matchedLine;
    }

    public void setMatchedLine(String matchedLine) {
        this.matchedLine = matchedLine == null ? "" : matchedLine.trim();
    }

    @Override
    public String toString() {
        return "Line " + line + " [" + ruleId + " / " + cwe + "]: " + description + " -> " + matchedLine;
    }
}
