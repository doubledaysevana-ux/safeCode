package com.safecode.auditor.settings;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.ui.ComboBox;
import com.intellij.ui.JBColor;
import com.intellij.ui.components.JBCheckBox;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBPasswordField;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.components.JBTextArea;
import com.intellij.ui.components.JBTextField;
import com.intellij.util.ui.FormBuilder;
import com.intellij.util.ui.JBUI;
import com.safecode.auditor.llm.LlmRequestConfig;
import com.safecode.auditor.llm.MultiProviderLlmClient;
import com.safecode.auditor.model.LlmProviderType;
import com.safecode.auditor.model.ProviderPreset;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.Nullable;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;
import java.util.Objects;

/**
 * SafeCode 设置面板：支持多模型快速预设、API Key 加密存储、模型拉取与连通性测试。
 */
public class SafeCodeSettingsConfigurable implements Configurable {

    private JPanel rootPanel;

    private ComboBox<ProviderPreset> presetCombo;
    private ComboBox<LlmProviderType> providerTypeCombo;
    private JBTextField baseUrlField;
    private JBPasswordField apiKeyField;
    private JBCheckBox showApiKeyCheck;
    private ComboBox<String> modelCombo;
    private JButton fetchModelsBtn;
    private JButton testConnectionBtn;
    private JBLabel connectionStatusLabel;

    private JSpinner temperatureSpinner;
    private JSpinner maxTokensSpinner;
    private JSpinner timeoutSpinner;
    private JBTextArea customHeadersArea;

    private JBCheckBox staticPreScanCheck;
    private JBCheckBox skipLowRiskCheck;
    private JBCheckBox callChainContextCheck;
    private JBCheckBox hashCacheCheck;
    private ComboBox<String> outputLangCombo;
    private JBTextArea customRulesArea;

    private char defaultEchoChar = '*';
    private String loadedApiKey = "";
    private boolean apiKeyDirty = false;
    private boolean internalUpdating = false;

    @Override
    public @Nls(capitalization = Nls.Capitalization.Title) String getDisplayName() {
        return "SafeCode AI Security Auditor";
    }

    @Override
    public @Nullable JComponent createComponent() {
        presetCombo = new ComboBox<>(ProviderPreset.all().toArray(new ProviderPreset[0]));
        providerTypeCombo = new ComboBox<>(LlmProviderType.values());
        baseUrlField = new JBTextField();
        apiKeyField = new JBPasswordField();
        defaultEchoChar = apiKeyField.getEchoChar();
        showApiKeyCheck = new JBCheckBox("显示密钥");

        modelCombo = new ComboBox<>();
        modelCombo.setEditable(true);
        fetchModelsBtn = new JButton("拉取模型列表");
        testConnectionBtn = new JButton("测试连接");
        connectionStatusLabel = new JBLabel("提示：API Key 将通过 IntelliJ PasswordSafe 加密保存。");
        connectionStatusLabel.setForeground(JBColor.GRAY);

        temperatureSpinner = new JSpinner(new SpinnerNumberModel(0.1, 0.0, 2.0, 0.05));
        maxTokensSpinner = new JSpinner(new SpinnerNumberModel(4096, 256, 32768, 256));
        timeoutSpinner = new JSpinner(new SpinnerNumberModel(120, 10, 600, 10));

        customHeadersArea = new JBTextArea(3, 40);
        customHeadersArea.setLineWrap(true);
        customHeadersArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        customHeadersArea.getEmptyText().setText("可选，每行一个 Header，例如：\nX-Gateway-Token: your-token\nX-Workspace: sec-audit");

        staticPreScanCheck = new JBCheckBox("启用 Java / JS 静态高危特征预扫描（提升 Sink 点召回率）");
        skipLowRiskCheck = new JBCheckBox("批量目录扫描时跳过纯 POJO/常量等低风险文件（节省 Token）");
        callChainContextCheck = new JBCheckBox("自动提取跨文件调用链上下文（Java PSI / MyBatis XML / JS 模块导入）");
        hashCacheCheck = new JBCheckBox("启用文件 SHA-256 审计结果缓存（未修改文件免重复调用模型）");
        outputLangCombo = new ComboBox<>(new String[]{"中文", "English"});

        customRulesArea = new JBTextArea(3, 40);
        customRulesArea.setLineWrap(true);
        customRulesArea.getEmptyText().setText("可选，补充团队内部安全规范，例如：\n1. 所有 Controller 接口必须标注 @RequiresPermissions 或 @PreAuthorize\n2. 禁止直接使用 Fastjson JSON.parseObject");

        JPanel apiKeyRow = new JPanel(new BorderLayout(8, 0));
        apiKeyRow.add(apiKeyField, BorderLayout.CENTER);
        apiKeyRow.add(showApiKeyCheck, BorderLayout.EAST);

        JPanel modelRow = new JPanel(new BorderLayout(8, 0));
        modelRow.add(modelCombo, BorderLayout.CENTER);
        JPanel modelBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        modelBtns.add(fetchModelsBtn);
        modelBtns.add(testConnectionBtn);
        modelRow.add(modelBtns, BorderLayout.EAST);

        JPanel paramRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        paramRow.add(new JBLabel("Temperature:"));
        paramRow.add(temperatureSpinner);
        paramRow.add(new JBLabel("Max Tokens:"));
        paramRow.add(maxTokensSpinner);
        paramRow.add(new JBLabel("超时(秒):"));
        paramRow.add(timeoutSpinner);

        JPanel formPanel = FormBuilder.createFormBuilder()
                .addLabeledComponent(new JBLabel("快速厂商预设:"), presetCombo, 1, false)
                .addLabeledComponent(new JBLabel("调用协议类型:"), providerTypeCombo, 1, false)
                .addLabeledComponent(new JBLabel("API Base URL:"), baseUrlField, 1, false)
                .addLabeledComponent(new JBLabel("API Key:"), apiKeyRow, 1, false)
                .addLabeledComponent(new JBLabel("模型名称:"), modelRow, 1, false)
                .addComponentToRightColumn(connectionStatusLabel, 2)
                .addLabeledComponent(new JBLabel("推理参数:"), paramRow, 1, false)
                .addLabeledComponent(new JBLabel("自定义 HTTP Headers:"), new JBScrollPane(customHeadersArea), 1, true)
                .addSeparator(8)
                .addComponent(new JBLabel("<html><b>安全审计策略</b></html>"), 4)
                .addComponent(staticPreScanCheck, 4)
                .addComponent(skipLowRiskCheck, 2)
                .addComponent(callChainContextCheck, 2)
                .addComponent(hashCacheCheck, 2)
                .addLabeledComponent(new JBLabel("报告输出语言:"), outputLangCombo, 4, false)
                .addLabeledComponent(new JBLabel("补充审计规则:"), new JBScrollPane(customRulesArea), 4, true)
                .addComponentFillVertically(new JPanel(), 0)
                .getPanel();

        formPanel.setBorder(JBUI.Borders.empty(8, 10));
        rootPanel = new JPanel(new BorderLayout());
        rootPanel.add(new JBScrollPane(formPanel), BorderLayout.CENTER);

        wireEvents();
        reset();
        return rootPanel;
    }

    private void wireEvents() {
        showApiKeyCheck.addActionListener(e ->
                apiKeyField.setEchoChar(showApiKeyCheck.isSelected() ? (char) 0 : defaultEchoChar)
        );

        apiKeyField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            private void markDirty() {
                if (!internalUpdating) {
                    apiKeyDirty = true;
                }
            }

            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                markDirty();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                markDirty();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                markDirty();
            }
        });

        presetCombo.addActionListener(e -> {
            if (internalUpdating) {
                return;
            }
            ProviderPreset preset = (ProviderPreset) presetCombo.getSelectedItem();
            if (preset == null) {
                return;
            }
            internalUpdating = true;
            try {
                providerTypeCombo.setSelectedItem(preset.getProviderType());
                baseUrlField.setText(preset.getDefaultBaseUrl());
                populateModels(preset.getSuggestedModels(), preset.getSuggestedModels().isEmpty() ? "" : preset.getSuggestedModels().get(0));
            } finally {
                internalUpdating = false;
            }
            loadApiKeyIntoField(preset.getProviderType());
        });

        providerTypeCombo.addActionListener(e -> {
            if (internalUpdating) {
                return;
            }
            LlmProviderType type = (LlmProviderType) providerTypeCombo.getSelectedItem();
            if (type != null) {
                loadApiKeyIntoField(type);
            }
        });

        fetchModelsBtn.addActionListener(e -> onFetchModels());
        testConnectionBtn.addActionListener(e -> onTestConnection());
    }

    private void loadApiKeyIntoField(LlmProviderType type) {
        apiKeyDirty = false;
        CredentialStore.loadApiKeyAsync(type, key -> {
            if (apiKeyField == null) {
                return;
            }
            internalUpdating = true;
            try {
                loadedApiKey = key == null ? "" : key;
                apiKeyField.setText(loadedApiKey);
            } finally {
                internalUpdating = false;
            }
        });
    }

    private void populateModels(List<String> models, String preferredModel) {
        DefaultComboBoxModel<String> model = new DefaultComboBoxModel<>();
        for (String m : models) {
            model.addElement(m);
        }
        modelCombo.setModel(model);
        if (preferredModel != null && !preferredModel.isBlank()) {
            modelCombo.setSelectedItem(preferredModel);
        }
    }

    private LlmRequestConfig buildConfigFromUi() {
        LlmProviderType type = (LlmProviderType) providerTypeCombo.getSelectedItem();
        if (type == null) {
            type = LlmProviderType.OPENAI_COMPATIBLE;
        }
        Object modelEditorValue = modelCombo.getEditor().getItem();
        String modelName = modelEditorValue == null ? "" : modelEditorValue.toString().trim();
        if (modelName.isEmpty() && modelCombo.getSelectedItem() != null) {
            modelName = modelCombo.getSelectedItem().toString().trim();
        }
        return new LlmRequestConfig(
                type,
                baseUrlField.getText().trim(),
                new String(apiKeyField.getPassword()).trim(),
                modelName,
                ((Number) temperatureSpinner.getValue()).doubleValue(),
                ((Number) maxTokensSpinner.getValue()).intValue(),
                ((Number) timeoutSpinner.getValue()).intValue(),
                customHeadersArea.getText()
        );
    }

    private void onFetchModels() {
        LlmRequestConfig config = buildConfigFromUi();
        fetchModelsBtn.setEnabled(false);
        connectionStatusLabel.setForeground(JBColor.GRAY);
        connectionStatusLabel.setText("正在拉取可用模型列表...");

        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                MultiProviderLlmClient client = new MultiProviderLlmClient();
                List<String> models = client.fetchAvailableModels(config);
                SwingUtilities.invokeLater(() -> {
                    fetchModelsBtn.setEnabled(true);
                    if (models.isEmpty()) {
                        connectionStatusLabel.setForeground(JBColor.ORANGE.darker());
                        connectionStatusLabel.setText("连接成功，但接口未返回模型列表，可手动输入模型名称。");
                    } else {
                        String current = config.getModelName();
                        populateModels(models, current.isEmpty() ? models.get(0) : current);
                        connectionStatusLabel.setForeground(new JBColor(0x16A34A, 0x4ADE80));
                        connectionStatusLabel.setText("成功获取 " + models.size() + " 个可用模型。");
                    }
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    fetchModelsBtn.setEnabled(true);
                    connectionStatusLabel.setForeground(JBColor.RED);
                    connectionStatusLabel.setText("拉取模型失败：" + ex.getMessage());
                });
            }
        });
    }

    private void onTestConnection() {
        LlmRequestConfig config = buildConfigFromUi();
        testConnectionBtn.setEnabled(false);
        connectionStatusLabel.setForeground(JBColor.GRAY);
        connectionStatusLabel.setText("正在发送测试请求到 " + config.getModelName() + " ...");

        long start = System.currentTimeMillis();
        ApplicationManager.getApplication().executeOnPooledThread(() -> {
            try {
                MultiProviderLlmClient client = new MultiProviderLlmClient();
                String reply = client.testConnection(config);
                long elapsed = System.currentTimeMillis() - start;
                SwingUtilities.invokeLater(() -> {
                    testConnectionBtn.setEnabled(true);
                    connectionStatusLabel.setForeground(new JBColor(0x16A34A, 0x4ADE80));
                    String preview = reply.replace('\n', ' ').trim();
                    if (preview.length() > 60) {
                        preview = preview.substring(0, 60) + "...";
                    }
                    connectionStatusLabel.setText("连接成功（耗时 " + elapsed + " ms）：" + preview);
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    testConnectionBtn.setEnabled(true);
                    connectionStatusLabel.setForeground(JBColor.RED);
                    connectionStatusLabel.setText("连接失败：" + ex.getMessage());
                });
            }
        });
    }

    @Override
    public boolean isModified() {
        SafeCodeSettingsState state = SafeCodeSettingsState.getInstance();
        Object modelItem = modelCombo.getEditor().getItem();
        String currentModel = modelItem == null ? "" : modelItem.toString().trim();
        ProviderPreset selectedPreset = (ProviderPreset) presetCombo.getSelectedItem();
        String currentPresetName = selectedPreset == null ? "" : selectedPreset.getDisplayName();
        String currentApiKey = new String(apiKeyField.getPassword()).trim();

        return providerTypeCombo.getSelectedItem() != state.getProviderType()
                || !Objects.equals(currentPresetName, state.getPresetName())
                || !Objects.equals(baseUrlField.getText().trim(), state.getBaseUrl())
                || !Objects.equals(currentModel, state.getModelName())
                || (apiKeyDirty && !Objects.equals(currentApiKey, loadedApiKey))
                || Math.abs(((Number) temperatureSpinner.getValue()).doubleValue() - state.getTemperature()) > 0.0001
                || ((Number) maxTokensSpinner.getValue()).intValue() != state.getMaxTokens()
                || ((Number) timeoutSpinner.getValue()).intValue() != state.getTimeoutSeconds()
                || !Objects.equals(customHeadersArea.getText(), state.getCustomHeaders())
                || staticPreScanCheck.isSelected() != state.isEnableStaticPreScan()
                || skipLowRiskCheck.isSelected() != state.isSkipLowRiskFilesInBatch()
                || callChainContextCheck.isSelected() != state.isEnableCallChainContext()
                || hashCacheCheck.isSelected() != state.isEnableHashCache()
                || !Objects.equals(outputLangCombo.getSelectedItem(), state.getOutputLanguage())
                || !Objects.equals(customRulesArea.getText(), state.getCustomAuditRules());
    }

    @Override
    public void apply() {
        SafeCodeSettingsState state = SafeCodeSettingsState.getInstance();
        ProviderPreset selectedPreset = (ProviderPreset) presetCombo.getSelectedItem();
        if (selectedPreset != null) {
            state.setPresetName(selectedPreset.getDisplayName());
        }
        LlmProviderType type = (LlmProviderType) providerTypeCombo.getSelectedItem();
        if (type != null) {
            state.setProviderType(type);
        }
        state.setBaseUrl(baseUrlField.getText().trim());

        Object modelItem = modelCombo.getEditor().getItem();
        String modelName = modelItem == null ? "" : modelItem.toString().trim();
        state.setModelName(modelName);

        state.setTemperature(((Number) temperatureSpinner.getValue()).doubleValue());
        state.setMaxTokens(((Number) maxTokensSpinner.getValue()).intValue());
        state.setTimeoutSeconds(((Number) timeoutSpinner.getValue()).intValue());
        state.setCustomHeaders(customHeadersArea.getText());

        state.setEnableStaticPreScan(staticPreScanCheck.isSelected());
        state.setSkipLowRiskFilesInBatch(skipLowRiskCheck.isSelected());
        state.setEnableCallChainContext(callChainContextCheck.isSelected());
        state.setEnableHashCache(hashCacheCheck.isSelected());
        Object lang = outputLangCombo.getSelectedItem();
        if (lang != null) {
            state.setOutputLanguage(lang.toString());
        }
        state.setCustomAuditRules(customRulesArea.getText());

        String currentKey = new String(apiKeyField.getPassword()).trim();
        LlmProviderType targetType = state.getProviderType();
        if (apiKeyDirty || !Objects.equals(currentKey, loadedApiKey)) {
            loadedApiKey = currentKey;
            apiKeyDirty = false;
            CredentialStore.saveApiKeyAsync(targetType, currentKey, null);
        }
    }

    @Override
    public void reset() {
        SafeCodeSettingsState state = SafeCodeSettingsState.getInstance();
        internalUpdating = true;
        try {
            ProviderPreset preset = ProviderPreset.findByName(state.getPresetName())
                    .orElse(ProviderPreset.all().get(0));
            presetCombo.setSelectedItem(preset);
            providerTypeCombo.setSelectedItem(state.getProviderType());
            baseUrlField.setText(state.getBaseUrl());
            populateModels(preset.getSuggestedModels(), state.getModelName());
            temperatureSpinner.setValue(state.getTemperature());
            maxTokensSpinner.setValue(state.getMaxTokens());
            timeoutSpinner.setValue(state.getTimeoutSeconds());
            customHeadersArea.setText(state.getCustomHeaders());

            staticPreScanCheck.setSelected(state.isEnableStaticPreScan());
            skipLowRiskCheck.setSelected(state.isSkipLowRiskFilesInBatch());
            callChainContextCheck.setSelected(state.isEnableCallChainContext());
            hashCacheCheck.setSelected(state.isEnableHashCache());
            outputLangCombo.setSelectedItem(state.getOutputLanguage());
            customRulesArea.setText(state.getCustomAuditRules());
        } finally {
            internalUpdating = false;
        }
        loadApiKeyIntoField(state.getProviderType());
    }
}
