package com.safecode.auditor.prompt;

import com.safecode.auditor.model.CodeAuditUnit;
import com.safecode.auditor.model.StaticRiskHint;
import com.safecode.auditor.settings.SafeCodeSettingsState;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class AuditPromptBuilderTest {

    @Test
    void buildsSystemAndUserPromptsWithCustomRulesAndHints() {
        SafeCodeSettingsState settings = new SafeCodeSettingsState();
        settings.setOutputLanguage("中文");
        settings.setCustomAuditRules("所有写入接口必须检查 @PreAuthorize");

        CodeAuditUnit unit = new CodeAuditUnit();
        unit.setFileName("OrderController.java");
        unit.setFilePath("src/OrderController.java");
        unit.setLanguage("Java");
        unit.setTotalLines(20);
        unit.setNumberedCode("  10 | Runtime.getRuntime().exec(cmd);\n");
        unit.setStaticHints(List.of(new StaticRiskHint(10, "JAVA_CMD_EXEC", "CWE-78", "命令执行", "Runtime.getRuntime().exec(cmd)")));
        unit.setCrossFileContext("### Called Project Method: OrderService.java:5-12");

        String sysPrompt = AuditPromptBuilder.buildSystemPrompt(settings);
        String userPrompt = AuditPromptBuilder.buildUserPrompt(unit);

        assertTrue(sysPrompt.contains("所有写入接口必须检查 @PreAuthorize"));
        assertTrue(sysPrompt.contains("中文"));
        assertTrue(userPrompt.contains("OrderController.java"));
        assertTrue(userPrompt.contains("JAVA_CMD_EXEC"));
        assertTrue(userPrompt.contains("Called Project Method"));
        assertTrue(userPrompt.contains("  10 | Runtime.getRuntime().exec(cmd);"));
    }
}
