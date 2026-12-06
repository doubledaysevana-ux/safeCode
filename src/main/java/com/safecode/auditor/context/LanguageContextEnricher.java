package com.safecode.auditor.context;

import com.intellij.openapi.extensions.ExtensionPointName;
import com.intellij.openapi.project.Project;
import com.intellij.psi.PsiFile;

/**
 * 跨文件语义上下文增强扩展点（Java PSI / JS 模块导入等）。
 */
public interface LanguageContextEnricher {

    ExtensionPointName<LanguageContextEnricher> EP_NAME =
            ExtensionPointName.create("com.safecode.auditor.contextEnricher");

    boolean supports(String language, PsiFile psiFile);

    String collectCrossFileContext(Project project, PsiFile psiFile, int startLine, int endLine);
}
