package com.safecode.auditor.context;

import com.intellij.openapi.editor.Document;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.roots.ProjectFileIndex;
import com.intellij.openapi.vfs.VirtualFile;
import com.intellij.psi.PsiDocumentManager;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.PsiMethod;
import com.intellij.psi.PsiMethodCallExpression;
import com.intellij.psi.PsiRecursiveElementWalkingVisitor;
import com.intellij.psi.search.FilenameIndex;
import com.intellij.psi.search.GlobalSearchScope;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Java PSI 跨文件调用链上下文提取器（必须在 ReadAction 内调用，且通过 safecode-java.xml 可选加载）：
 * 1. 自动追踪目标范围内的跨文件方法调用（如 Controller -> ServiceImpl），提取被调方法实现片段。
 * 2. 若调用了 *Mapper / *Dao 方法，自动检索项目中的 *Mapper.xml 提取对应 SQL 语句片段，辅助发现隐藏的 ${} SQL 注入。
 */
public class JavaPsiContextEnricher implements LanguageContextEnricher {

    private static final int MAX_CALLEES = 6;
    private static final int MAX_LINES_PER_SNIPPET = 45;

    @Override
    public boolean supports(String language, PsiFile psiFile) {
        return "Java".equalsIgnoreCase(language) && psiFile instanceof PsiJavaFile;
    }

    @Override
    public String collectCrossFileContext(Project project, PsiFile psiFile, int startLine, int endLine) {
        if (!(psiFile instanceof PsiJavaFile javaFile)) {
            return "";
        }
        Document doc = PsiDocumentManager.getInstance(project).getDocument(psiFile);
        if (doc == null) {
            return "";
        }

        ProjectFileIndex fileIndex = ProjectFileIndex.getInstance(project);
        VirtualFile currentVFile = psiFile.getVirtualFile();
        StringBuilder out = new StringBuilder();
        Set<PsiMethod> visitedMethods = new LinkedHashSet<>();
        Set<String> mapperCandidates = new LinkedHashSet<>();

        javaFile.accept(new PsiRecursiveElementWalkingVisitor() {
            @Override
            public void visitElement(@NotNull com.intellij.psi.PsiElement element) {
                super.visitElement(element);
                if (visitedMethods.size() >= MAX_CALLEES && mapperCandidates.size() >= MAX_CALLEES) {
                    return;
                }
                if (element instanceof PsiMethodCallExpression call) {
                    int line = doc.getLineNumber(call.getTextOffset()) + 1;
                    if (line < startLine || line > endLine) {
                        return;
                    }
                    PsiMethod target = call.resolveMethod();
                    if (target == null) {
                        return;
                    }
                    PsiFile targetFile = target.getContainingFile();
                    if (targetFile == null) {
                        return;
                    }
                    VirtualFile targetVFile = targetFile.getVirtualFile();
                    if (targetVFile == null || targetVFile.equals(currentVFile) || !fileIndex.isInSourceContent(targetVFile)) {
                        return;
                    }

                    if (target.getContainingClass() != null) {
                        String className = target.getContainingClass().getName();
                        if (className != null && (className.endsWith("Mapper") || className.endsWith("Dao"))) {
                            mapperCandidates.add(className + ":" + target.getName());
                        }
                    }

                    if (target.getBody() != null && visitedMethods.size() < MAX_CALLEES) {
                        visitedMethods.add(target);
                    }
                }
            }
        });

        for (PsiMethod method : visitedMethods) {
            PsiFile targetFile = method.getContainingFile();
            if (targetFile == null || targetFile.getVirtualFile() == null) {
                continue;
            }
            Document targetDoc = PsiDocumentManager.getInstance(project).getDocument(targetFile);
            if (targetDoc == null) {
                continue;
            }
            int mStart = targetDoc.getLineNumber(method.getTextRange().getStartOffset()) + 1;
            int mEnd = targetDoc.getLineNumber(method.getTextRange().getEndOffset()) + 1;
            int clampedEnd = Math.min(mEnd, mStart + MAX_LINES_PER_SNIPPET - 1);

            out.append("### Called Project Method: ")
                    .append(targetFile.getVirtualFile().getName())
                    .append(":")
                    .append(mStart)
                    .append("-")
                    .append(clampedEnd)
                    .append("\n```java\n");
            String[] lines = targetDoc.getText().split("\\R", -1);
            out.append(CodeContextExtractor.formatNumberedLines(lines, mStart, clampedEnd));
            out.append("```\n\n");
        }

        if (!mapperCandidates.isEmpty()) {
            appendMyBatisXmlContext(project, mapperCandidates, out);
        }

        return out.toString().trim();
    }

    private void appendMyBatisXmlContext(Project project, Set<String> mapperCandidates, StringBuilder out) {
        Collection<VirtualFile> xmlFiles = FilenameIndex.getAllFilesByExt(
                project,
                "xml",
                GlobalSearchScope.projectScope(project)
        );
        int attached = 0;
        for (String candidate : mapperCandidates) {
            if (attached >= 4) {
                break;
            }
            int sep = candidate.indexOf(':');
            if (sep <= 0) {
                continue;
            }
            String mapperName = candidate.substring(0, sep);
            String methodName = candidate.substring(sep + 1);
            Pattern tagPattern = Pattern.compile(
                    "<(select|insert|update|delete)\\b[^>]*\\bid\\s*=\\s*[\"']" + Pattern.quote(methodName) + "[\"'][\\s\\S]*?</\\1>"
            );

            for (VirtualFile xmlFile : xmlFiles) {
                if (!xmlFile.getNameWithoutExtension().equalsIgnoreCase(mapperName)
                        && !xmlFile.getPath().contains(mapperName)) {
                    continue;
                }
                try {
                    if (xmlFile.getLength() > 512_000) {
                        continue;
                    }
                    String xmlText = new String(xmlFile.contentsToByteArray(), StandardCharsets.UTF_8);
                    Matcher matcher = tagPattern.matcher(xmlText);
                    if (matcher.find()) {
                        out.append("### Related MyBatis SQL (")
                                .append(xmlFile.getName())
                                .append(" -> ")
                                .append(methodName)
                                .append(")\n```xml\n")
                                .append(matcher.group())
                                .append("\n```\n\n");
                        attached++;
                        break;
                    }
                } catch (Exception ignored) {
                }
            }
        }
    }
}
