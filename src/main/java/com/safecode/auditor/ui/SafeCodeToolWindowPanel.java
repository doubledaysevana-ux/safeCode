package com.safecode.auditor.ui;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.fileEditor.FileEditorManager;
import com.intellij.openapi.fileEditor.OpenFileDescriptor;
import com.intellij.openapi.options.ShowSettingsUtil;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.openapi.ui.Messages;
import com.intellij.openapi.vfs.LocalFileSystem;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.ui.JBColor;
import com.intellij.ui.JBSplitter;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTabbedPane;
import com.intellij.ui.table.JBTable;
import com.intellij.util.ui.JBUI;
import com.safecode.auditor.annotator.ApplyAiFixIntentionAction;
import com.safecode.auditor.model.AuditVulnerability;
import com.safecode.auditor.model.Severity;
import com.safecode.auditor.report.MarkdownReportExporter;
import com.safecode.auditor.service.AuditSessionService;
import com.safecode.auditor.service.AuditTaskRunner;
import com.safecode.auditor.settings.SafeCodeSettingsConfigurable;
import com.safecode.auditor.settings.SafeCodeSettingsState;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * 右侧 SafeCode 安全审计工具窗口主面板。
 */
public class SafeCodeToolWindowPanel extends JPanel implements AuditSessionService.AuditListener {

    private final Project project;
    private final AuditSessionService session;

    private final JBLabel modelStatusLabel = new JBLabel();
    private final JButton auditCurrentBtn = new JButton("审计当前文件");
    private final JButton stopBtn = new JButton("停止任务");
    private final ComboBox<String> severityFilterCombo = new ComboBox<>(new String[]{
            "全部等级", "仅严重 + 高危", "中危及以上"
    });
    private final JButton clearBtn = new JButton("清空");
    private final JButton exportBtn = new JButton("导出报告");
    private final JButton settingsBtn = new JButton("模型设置");

    private final VulnerabilityTableModel tableModel = new VulnerabilityTableModel();
    private final JBTable vulnTable = new JBTable(tableModel);

    private final JEditorPane detailPane = new JEditorPane("text/html", "");
    private final JButton jumpToCodeBtn = new JButton("跳转到代码行");
    private final JButton dismissBtn = new JButton("标记忽略");

    private final JTextArea vulnerableCodeArea = new JTextArea();
    private final JTextArea fixedCodeArea = new JTextArea();
    private final JButton copyFixBtn = new JButton("复制修复代码");
    private final JButton applyFixBtn = new JButton("一键应用修复到源码");

    private final JTextArea logArea = new JTextArea();

    public SafeCodeToolWindowPanel(Project project) {
        super(new BorderLayout());
        this.project = project;
        this.session = AuditSessionService.getInstance(project);

        initUi();
        session.addListener(this);
        refreshModelLabel();
        refreshFindingsTable();
        for (String line : session.getLogs()) {
            logArea.append(line + "\n");
        }
        stopBtn.setEnabled(session.isRunning());
    }

    private void initUi() {
        // 1. 顶部工具栏
        JPanel topBar = new JPanel(new BorderLayout(8, 4));
        topBar.setBorder(JBUI.Borders.empty(6, 8));

        JPanel leftActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        leftActions.add(auditCurrentBtn);
        leftActions.add(stopBtn);
        leftActions.add(new JBLabel("过滤:"));
        leftActions.add(severityFilterCombo);
        leftActions.add(clearBtn);
        leftActions.add(exportBtn);
        leftActions.add(settingsBtn);

        modelStatusLabel.setForeground(JBColor.GRAY);
        topBar.add(leftActions, BorderLayout.CENTER);
        topBar.add(modelStatusLabel, BorderLayout.SOUTH);
        add(topBar, BorderLayout.NORTH);

        // 2. 漏洞表格
        vulnTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        vulnTable.setRowHeight(24);
        vulnTable.getColumnModel().getColumn(0).setPreferredWidth(68);
        vulnTable.getColumnModel().getColumn(0).setMaxWidth(85);
        vulnTable.getColumnModel().getColumn(1).setPreferredWidth(240);
        vulnTable.getColumnModel().getColumn(2).setPreferredWidth(85);
        vulnTable.getColumnModel().getColumn(2).setMaxWidth(110);
        vulnTable.getColumnModel().getColumn(3).setPreferredWidth(180);
        vulnTable.getColumnModel().getColumn(4).setPreferredWidth(70);
        vulnTable.getColumnModel().getColumn(4).setMaxWidth(90);
        vulnTable.getColumnModel().getColumn(0).setCellRenderer(new SeverityCellRenderer());

        vulnTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateSelectedDetail();
            }
        });
        vulnTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    jumpToSelectedFinding();
                }
            }
        });

        // 3. 底部详情 Tabs
        JBTabbedPane detailTabs = new JBTabbedPane();

        // Tab 1: 漏洞详情
        detailPane.setEditable(false);
        detailPane.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        JPanel detailPanel = new JPanel(new BorderLayout());
        detailPanel.add(new JBScrollPane(detailPane), BorderLayout.CENTER);
        JPanel detailActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        detailActions.add(jumpToCodeBtn);
        detailActions.add(dismissBtn);
        detailPanel.add(detailActions, BorderLayout.SOUTH);
        detailTabs.addTab("漏洞详情", detailPanel);

        // Tab 2: 修复代码对比
        configureCodeArea(vulnerableCodeArea);
        configureCodeArea(fixedCodeArea);
        JPanel diffGrid = new JPanel(new GridLayout(1, 2, 8, 0));
        diffGrid.setBorder(JBUI.Borders.empty(4));
        diffGrid.add(wrapTitledPane("原始风险代码", new JBScrollPane(vulnerableCodeArea)));
        diffGrid.add(wrapTitledPane("AI 建议修复代码", new JBScrollPane(fixedCodeArea)));

        JPanel fixPanel = new JPanel(new BorderLayout());
        fixPanel.add(diffGrid, BorderLayout.CENTER);
        JPanel fixActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        fixActions.add(copyFixBtn);
        fixActions.add(applyFixBtn);
        fixPanel.add(fixActions, BorderLayout.SOUTH);
        detailTabs.addTab("修复代码对比", fixPanel);

        // Tab 3: 运行日志
        logArea.setEditable(false);
        logArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        detailTabs.addTab("运行日志", new JBScrollPane(logArea));

        JBSplitter splitter = new JBSplitter(true, 0.44f);
        splitter.setFirstComponent(new JBScrollPane(vulnTable));
        splitter.setSecondComponent(detailTabs);
        add(splitter, BorderLayout.CENTER);

        wireButtonActions();
        clearDetails();
    }

    private void wireButtonActions() {
        auditCurrentBtn.addActionListener(e -> {
            VirtualFile[] selected = FileEditorManager.getInstance(project).getSelectedFiles();
            if (selected.length == 0) {
                Messages.showInfoMessage(project, "请先在编辑器中打开需要审计的源码文件。", "SafeCode 提示");
                return;
            }
            AuditTaskRunner.auditFiles(project, List.of(selected[0]));
        });

        stopBtn.addActionListener(e -> session.cancelRunningTask());
        severityFilterCombo.addActionListener(e -> refreshFindingsTable());
        clearBtn.addActionListener(e -> session.clearAll());

        exportBtn.addActionListener(e -> {
            List<AuditVulnerability> all = session.getFindings();
            if (all.isEmpty()) {
                Messages.showInfoMessage(project, "当前没有可导出的漏洞审计结果。", "SafeCode 提示");
                return;
            }
            SafeCodeSettingsState s = SafeCodeSettingsState.getInstance();
            String providerInfo = s.getProviderType().getDisplayName() + " / " + s.getModelName();
            try {
                boolean saved = MarkdownReportExporter.exportWithDialog(project, providerInfo, all);
                if (saved) {
                    session.appendLog("已成功导出 Markdown 安全审计报告。");
                }
            } catch (Exception ex) {
                Messages.showErrorDialog(project, "导出报告失败：" + ex.getMessage(), "SafeCode 错误");
            }
        });

        settingsBtn.addActionListener(e -> {
            ShowSettingsUtil.getInstance().showSettingsDialog(project, SafeCodeSettingsConfigurable.class);
            refreshModelLabel();
        });

        jumpToCodeBtn.addActionListener(e -> jumpToSelectedFinding());

        dismissBtn.addActionListener(e -> {
            AuditVulnerability selected = getSelectedFinding();
            if (selected != null) {
                session.dismissFinding(selected.getId());
            }
        });

        copyFixBtn.addActionListener(e -> {
            AuditVulnerability selected = getSelectedFinding();
            if (selected != null && !selected.getFixedCode().isBlank()) {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new StringSelection(selected.getFixedCode()), null);
                session.appendLog("已复制修复代码到剪贴板。");
            }
        });

        applyFixBtn.addActionListener(e -> {
            AuditVulnerability selected = getSelectedFinding();
            if (selected == null || selected.getFixedCode().isBlank()) {
                return;
            }
            int confirm = Messages.showYesNoDialog(
                    project,
                    "确认用 AI 建议代码替换 [" + selected.getLocationDisplay() + "] 吗？\n替换后可使用 Ctrl+Z 撤销。",
                    "确认应用安全修复",
                    Messages.getQuestionIcon()
            );
            if (confirm == Messages.YES) {
                boolean applied = ApplyAiFixIntentionAction.applyFixByFilePath(project, selected);
                if (!applied) {
                    Messages.showWarningDialog(project, "未能定位目标文件或行范围，请手动参考修复代码修改。", "SafeCode 提示");
                }
            }
        });
    }

    private void refreshModelLabel() {
        SafeCodeSettingsState s = SafeCodeSettingsState.getInstance();
        String text = String.format("当前引擎: %s | 模型: %s | 发现风险: %d",
                s.getProviderType().getDisplayName(),
                s.getModelName().isBlank() ? "未配置" : s.getModelName(),
                tableModel.getRowCount());
        modelStatusLabel.setText(text);
    }

    private void refreshFindingsTable() {
        List<AuditVulnerability> all = session.getFindings();
        int filterIdx = severityFilterCombo.getSelectedIndex();
        List<AuditVulnerability> filtered = new ArrayList<>();
        for (AuditVulnerability v : all) {
            if (filterIdx == 1 && v.getSeverity().getWeight() < Severity.HIGH.getWeight()) {
                continue;
            }
            if (filterIdx == 2 && v.getSeverity().getWeight() < Severity.MEDIUM.getWeight()) {
                continue;
            }
            filtered.add(v);
        }
        tableModel.setRows(filtered);
        refreshModelLabel();
        if (filtered.isEmpty()) {
            clearDetails();
        } else if (vulnTable.getSelectedRow() < 0) {
            vulnTable.setRowSelectionInterval(0, 0);
        }
    }

    private AuditVulnerability getSelectedFinding() {
        int row = vulnTable.getSelectedRow();
        return tableModel.getAt(row);
    }

    private void updateSelectedDetail() {
        AuditVulnerability v = getSelectedFinding();
        if (v == null) {
            clearDetails();
            return;
        }
        jumpToCodeBtn.setEnabled(true);
        dismissBtn.setEnabled(true);
        boolean hasFix = v.getFixedCode() != null && !v.getFixedCode().isBlank();
        copyFixBtn.setEnabled(hasFix);
        applyFixBtn.setEnabled(hasFix);

        detailPane.setText(buildDetailHtml(v));
        detailPane.setCaretPosition(0);

        vulnerableCodeArea.setText(v.getCodeSnippet().isBlank() ? "(模型未返回原始片段，可双击表格跳转到对应行查看)" : v.getCodeSnippet());
        vulnerableCodeArea.setCaretPosition(0);
        fixedCodeArea.setText(hasFix ? v.getFixedCode() : "(当前条目未提供自动替换代码，请参考修复建议手动加固)");
        fixedCodeArea.setCaretPosition(0);
    }

    private void clearDetails() {
        jumpToCodeBtn.setEnabled(false);
        dismissBtn.setEnabled(false);
        copyFixBtn.setEnabled(false);
        applyFixBtn.setEnabled(false);
        detailPane.setText("<html><body style='font-family:sans-serif;color:#666;padding:12px;'>"
                + "请在编辑器中右键选择 <b>SafeCode AI 安全审计</b>，或点击上方 <b>审计当前文件</b> 开始审计。"
                + "</body></html>");
        vulnerableCodeArea.setText("");
        fixedCodeArea.setText("");
    }

    private void jumpToSelectedFinding() {
        AuditVulnerability v = getSelectedFinding();
        if (v == null || v.getFilePath().isBlank()) {
            return;
        }
        VirtualFile file = LocalFileSystem.getInstance().findFileByPath(v.getFilePath());
        if (file == null) {
            return;
        }
        new OpenFileDescriptor(project, file, Math.max(0, v.getStartLine() - 1), 0).navigate(true);
    }

    private static String buildDetailHtml(AuditVulnerability v) {
        StringBuilder sb = new StringBuilder("<html><body style='font-family:sans-serif;padding:8px;'>");
        sb.append("<h3 style='margin:0 0 6px 0;'>[")
                .append(escape(v.getSeverity().getDisplayName()))
                .append("] ")
                .append(escape(v.getTitle()))
                .append("</h3>");
        sb.append("<p style='margin:4px 0;'><b>位置：</b><code>")
                .append(escape(v.getFilePath())).append(":").append(v.getStartLine()).append("-").append(v.getEndLine())
                .append("</code> &nbsp; | &nbsp; <b>CWE：</b><code>")
                .append(escape(v.getCwe().isEmpty() ? "N/A" : v.getCwe()))
                .append("</code> &nbsp; | &nbsp; <b>分类：</b>")
                .append(escape(v.getCategory()))
                .append(" &nbsp; | &nbsp; <b>置信度：</b>")
                .append(escape(v.getConfidence()))
                .append("</p>");

        if (!v.getSourceToSink().isBlank()) {
            sb.append("<p style='margin:6px 0;'><b>污点传播路径 (Source → Sink)：</b><br/>")
                    .append(escape(v.getSourceToSink()).replace("\n", "<br/>"))
                    .append("</p>");
        }
        if (!v.getDescription().isBlank()) {
            sb.append("<p style='margin:6px 0;'><b>漏洞原理与风险分析：</b><br/>")
                    .append(escape(v.getDescription()).replace("\n", "<br/>"))
                    .append("</p>");
        }
        if (!v.getPocHint().isBlank()) {
            sb.append("<p style='margin:6px 0;'><b>攻击利用思路 (PoC Hint)：</b><br/>")
                    .append(escape(v.getPocHint()).replace("\n", "<br/>"))
                    .append("</p>");
        }
        if (!v.getRecommendation().isBlank()) {
            sb.append("<p style='margin:6px 0;'><b>安全加固建议：</b><br/>")
                    .append(escape(v.getRecommendation()).replace("\n", "<br/>"))
                    .append("</p>");
        }
        sb.append("</body></html>");
        return sb.toString();
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static void configureCodeArea(JTextArea area) {
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setTabSize(4);
    }

    private static JPanel wrapTitledPane(String title, JComponent content) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createTitledBorder(title));
        p.add(content, BorderLayout.CENTER);
        return p;
    }

    @Override
    public void onFindingsUpdated() {
        SwingUtilities.invokeLater(this::refreshFindingsTable);
    }

    @Override
    public void onLogAppended(String line) {
        SwingUtilities.invokeLater(() -> {
            logArea.append(line + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    @Override
    public void onRunningStateChanged(boolean running) {
        SwingUtilities.invokeLater(() -> {
            stopBtn.setEnabled(running);
            auditCurrentBtn.setEnabled(!running);
            refreshModelLabel();
        });
    }

    private static final class VulnerabilityTableModel extends AbstractTableModel {
        private static final String[] COLUMNS = {"等级", "漏洞名称", "CWE", "文件位置", "置信度"};
        private List<AuditVulnerability> rows = new ArrayList<>();

        public void setRows(List<AuditVulnerability> newRows) {
            this.rows = new ArrayList<>(newRows);
            fireTableDataChanged();
        }

        public AuditVulnerability getAt(int row) {
            if (row < 0 || row >= rows.size()) {
                return null;
            }
            return rows.get(row);
        }

        @Override
        public int getRowCount() {
            return rows.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public Object getValueAt(int rowIndex, int columnIndex) {
            AuditVulnerability v = rows.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> v.getSeverity();
                case 1 -> v.getTitle();
                case 2 -> v.getCwe().isEmpty() ? "-" : v.getCwe();
                case 3 -> v.getLocationDisplay();
                case 4 -> v.getConfidence();
                default -> "";
            };
        }
    }

    private static final class SeverityCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(
                JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column
        ) {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setHorizontalAlignment(SwingConstants.CENTER);
            if (value instanceof Severity s) {
                setText(s.getDisplayName());
                if (!isSelected) {
                    setForeground(s.getForeground());
                    setBackground(s.getBackground());
                }
            }
            return this;
        }
    }
}
