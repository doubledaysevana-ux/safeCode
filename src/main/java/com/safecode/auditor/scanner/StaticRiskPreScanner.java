package com.safecode.auditor.scanner;

import com.safecode.auditor.model.StaticRiskHint;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 轻量级静态高危特征预扫描器（Java / MyBatis XML / JavaScript / TypeScript）。
 * 1. 快速识别常见高危 Sink 点与 Web 入口，作为提示线索提供给大模型做进一步污点分析。
 * 2. 在批量目录扫描时过滤纯 POJO / 常量 / 无风险文件，节省大模型 Token 与耗时。
 */
public final class StaticRiskPreScanner {

    private record Rule(String ruleId, String cwe, String description, Pattern pattern) {
    }

    private static final List<Rule> JAVA_RULES = List.of(
            new Rule("JAVA_SQLI_JDBC", "CWE-89", "疑似 JDBC/JPA SQL 语句字符串拼接",
                    Pattern.compile("(executeQuery|executeUpdate|execute|prepareStatement|createNativeQuery)\\s*\\([^;]*\\+")),
            new Rule("JAVA_SQLI_MYBATIS_ANNO", "CWE-89", "MyBatis 注解 SQL 中使用 ${} 拼接（非 #{} 预编译）",
                    Pattern.compile("@(Select|Update|Delete|Insert)\\s*\\(.*\\$\\{")),
            new Rule("JAVA_CMD_EXEC", "CWE-78", "调用系统命令执行 API（需检查参数是否外部可控）",
                    Pattern.compile("(Runtime\\.getRuntime\\(\\)\\.exec|new\\s+ProcessBuilder)\\s*\\(")),
            new Rule("JAVA_DESER_OIS", "CWE-502", "原生 ObjectInputStream 反序列化调用",
                    Pattern.compile("ObjectInputStream|\\.readObject\\s*\\(")),
            new Rule("JAVA_DESER_FASTJSON", "CWE-502", "Fastjson 反序列化或开启 AutoType",
                    Pattern.compile("JSON\\.(parseObject|parse)\\s*\\(|setAutoTypeSupport\\s*\\(\\s*true")),
            new Rule("JAVA_DESER_JACKSON_YAML", "CWE-502", "Jackson DefaultTyping / SnakeYAML / XMLDecoder 反序列化",
                    Pattern.compile("enableDefaultTyping|activateDefaultTyping|new\\s+Yaml\\s*\\(|XMLDecoder")),
            new Rule("JAVA_XXE", "CWE-611", "XML 解析器实例化（需确认是否已禁用 DOCTYPE 和外部实体）",
                    Pattern.compile("(DocumentBuilderFactory|SAXParserFactory|XMLInputFactory)\\.newInstance|new\\s+SAXReader\\s*\\(")),
            new Rule("JAVA_SSRF", "CWE-918", "服务端发起 HTTP/URL 网络请求（需确认目标 URL 是否可控）",
                    Pattern.compile("(new\\s+URL\\s*\\(|URI\\.create\\s*\\(|\\.openConnection\\s*\\(|restTemplate\\.(getFor|postFor|exchange)|HttpClient|OkHttpClient)")),
            new Rule("JAVA_FILE_TRAVERSAL", "CWE-22", "文件读写或路径构造操作（需检查路径穿越 ../ 与规范化校验）",
                    Pattern.compile("(new\\s+File\\s*\\(|new\\s+FileInputStream\\s*\\(|new\\s+FileOutputStream\\s*\\(|Files\\.(read|write|copy|move)|Paths\\.get\\s*\\()")),
            new Rule("JAVA_UPLOAD_ZIPSLIP", "CWE-434", "文件上传或压缩包解压（需检查后缀白名单与 Zip Slip 路径穿越）",
                    Pattern.compile("MultipartFile|\\.transferTo\\s*\\(|\\.getOriginalFilename\\s*\\(|ZipEntry|\\.getName\\s*\\(")),
            new Rule("JAVA_SPEL_OGNL_EVAL", "CWE-94", "动态表达式/脚本引擎执行（SpEL / OGNL / ScriptEngine）",
                    Pattern.compile("SpelExpressionParser|parseExpression\\s*\\(|Ognl\\.getValue|ScriptEngine|\\.eval\\s*\\(")),
            new Rule("JAVA_REDIRECT", "CWE-601", "HTTP 重定向调用（需检查是否校验目标域名白名单）",
                    Pattern.compile("sendRedirect\\s*\\(|\"redirect:\"\\s*\\+")),
            new Rule("JAVA_CORS_WILDCARD", "CWE-942", "CORS 跨域允许任意来源 (*)",
                    Pattern.compile("@CrossOrigin\\s*\\([^)]*\\*|Access-Control-Allow-Origin[^\\n]*\\*")),
            new Rule("JAVA_WEAK_CRYPTO", "CWE-327", "弱哈希(MD5/SHA1)、弱对称加密(DES/ECB)或弱伪随机数(Random)",
                    Pattern.compile("MessageDigest\\.getInstance\\s*\\(\\s*\"(MD5|SHA-1|SHA1)\"|Cipher\\.getInstance\\s*\\(\\s*\"(DES|AES/ECB)|new\\s+Random\\s*\\(")),
            new Rule("JAVA_HARDCODED_SECRET", "CWE-798", "疑似硬编码密码、API Key 或云厂商密钥",
                    Pattern.compile("(?i)(password|passwd|secret|apiKey|api_key|accessKey|privateKey)\\s*=\\s*\"[^\"]{6,}\"|sk-[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16}"))
    );

    private static final List<Rule> XML_RULES = List.of(
            new Rule("MYBATIS_XML_SQLI", "CWE-89", "MyBatis XML 中使用 ${...} 字符串插值，存在 SQL 注入风险",
                    Pattern.compile("\\$\\{[A-Za-z0-9_.]+}")),
            new Rule("XML_HARDCODED_SECRET", "CWE-798", "配置文件中疑似存在明文凭证或密钥",
                    Pattern.compile("(?i)(password|secret|accessKey|apiKey)[\"':=\\s]+[^\\s\"'<]{6,}"))
    );

    private static final List<Rule> JS_RULES = List.of(
            new Rule("JS_DOM_XSS", "CWE-79", "DOM XSS 高危赋值/写入点（innerHTML / outerHTML / document.write / jQuery html）",
                    Pattern.compile("\\.(innerHTML|outerHTML)\\s*=|document\\.write(ln)?\\s*\\(|\\.html\\s*\\(")),
            new Rule("JS_FRAMEWORK_XSS", "CWE-79", "React/Vue 非转义 HTML 渲染（dangerouslySetInnerHTML / v-html）",
                    Pattern.compile("dangerouslySetInnerHTML|v-html\\b")),
            new Rule("JS_CODE_EXEC", "CWE-94", "动态代码执行（eval / new Function / 字符串定时器 / vm）",
                    Pattern.compile("\\beval\\s*\\(|new\\s+Function\\s*\\(|setTimeout\\s*\\(\\s*['\"`]|vm\\.runIn(New|This)?Context\\s*\\(")),
            new Rule("JS_CMD_INJECTION", "CWE-78", "Node.js 子进程命令执行（child_process / exec / execSync）",
                    Pattern.compile("child_process|\\b(exec|execSync|spawn|spawnSync)\\s*\\(")),
            new Rule("JS_SQL_TEMPLATE_INJECTION", "CWE-89", "模板字符串拼接 SQL 语句",
                    Pattern.compile("(?i)`[^`]*(SELECT|INSERT|UPDATE|DELETE)\\b[^`]*\\$\\{")),
            new Rule("JS_NOSQL_INJECTION", "CWE-943", "MongoDB/NoSQL 查询直接传入未校验对象或 $where",
                    Pattern.compile("\\$where|\\.(find|findOne|updateOne|deleteOne)\\s*\\(\\s*req\\.(body|query|params)")),
            new Rule("JS_PROTO_POLLUTION", "CWE-1321", "访问 __proto__ 或 constructor.prototype（注意原型链污染风险）",
                    Pattern.compile("__proto__|constructor\\s*\\[\\s*['\"]prototype['\"]\\s*]|constructor\\.prototype")),
            new Rule("JS_SSRF", "CWE-918", "HTTP 客户端请求参数直接引用请求输入（需检查 SSRF）",
                    Pattern.compile("(axios|fetch|got|request)(\\.[a-zA-Z]+)?\\s*\\(\\s*req\\.(query|body|params)")),
            new Rule("JS_PATH_TRAVERSAL", "CWE-22", "Node.js fs 文件操作引用外部请求参数或路径拼接",
                    Pattern.compile("fs\\.(readFile|readFileSync|writeFile|writeFileSync|createReadStream|unlink|unlinkSync)\\s*\\([^\\n]*(req\\.|\\+)")),
            new Rule("JS_OPEN_REDIRECT", "CWE-601", "URL 重定向或 location 赋值直接关联外部参数",
                    Pattern.compile("(res\\.redirect|window\\.location(\\.href)?|location\\.href|location\\.assign)\\s*[=(]\\s*(req\\.|location\\.search)")),
            new Rule("JS_POSTMESSAGE", "CWE-346", "postMessage 监听（需校验 event.origin 白名单）",
                    Pattern.compile("addEventListener\\s*\\(\\s*['\"]message['\"]")),
            new Rule("JS_JWT_DECODE", "CWE-347", "使用 jwt.decode()（注意：decode 不验证签名，应确认是否使用 jwt.verify）",
                    Pattern.compile("jwt\\.decode\\s*\\(")),
            new Rule("JS_WEAK_RANDOM_OR_SECRET", "CWE-798", "疑似硬编码 Token/密钥或安全场景使用 Math.random()",
                    Pattern.compile("(?i)(jwt_secret|apiKey|api_key|secret|password)\\s*[:=]\\s*['\"`][^'\"`]{6,}['\"`]|sk-[A-Za-z0-9]{20,}|Math\\.random\\s*\\("))
    );

    private static final Pattern JAVA_WEB_OR_SERVICE_MARKER = Pattern.compile(
            "@(RestController|Controller|RequestMapping|GetMapping|PostMapping|PutMapping|DeleteMapping|PatchMapping|WebServlet|Service|Component|Mapper|Repository|PreAuthorize|Secured|Aspect)"
    );

    private static final Pattern JS_ROUTE_OR_HANDLER_MARKER = Pattern.compile(
            "(app|router)\\.(get|post|put|delete|patch|use)\\s*\\(|export\\s+(default\\s+)?(async\\s+)?function|module\\.exports|addEventListener\\s*\\("
    );

    private StaticRiskPreScanner() {
    }

    public static List<StaticRiskHint> scan(String language, String content) {
        if (content == null || content.isBlank()) {
            return List.of();
        }
        String normalizedLang = language == null ? "" : language.toLowerCase(Locale.ROOT);
        List<Rule> rules = selectRules(normalizedLang);
        if (rules.isEmpty()) {
            return List.of();
        }

        List<StaticRiskHint> hints = new ArrayList<>();
        String[] lines = content.split("\\R", -1);
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();
            if (trimmed.isEmpty() || isCommentLine(trimmed)) {
                continue;
            }
            for (Rule rule : rules) {
                if (rule.pattern().matcher(line).find()) {
                    hints.add(new StaticRiskHint(i + 1, rule.ruleId(), rule.cwe(), rule.description(), trimmed));
                    if (hints.size() >= 40) {
                        return hints;
                    }
                }
            }
        }
        return hints;
    }

    /**
     * 判断文件在批量扫描模式下是否值得送往大模型审计（过滤纯 POJO / 常量类 / 空接口）。
     */
    public static boolean hasAuditWorthiness(String language, String content, List<StaticRiskHint> hints) {
        if (hints != null && !hints.isEmpty()) {
            return true;
        }
        if (content == null || content.isBlank()) {
            return false;
        }
        String lang = language == null ? "" : language.toLowerCase(Locale.ROOT);
        if ("java".equals(lang)) {
            if (JAVA_WEB_OR_SERVICE_MARKER.matcher(content).find()) {
                return true;
            }
            // 包含鉴权、SQL、请求、加密关键词的业务逻辑类也保留审计
            String lower = content.toLowerCase(Locale.ROOT);
            return lower.contains("httpservletrequest")
                    || lower.contains("authentication")
                    || lower.contains("authorization")
                    || lower.contains("password")
                    || lower.contains("token")
                    || lower.contains("jwt");
        }
        if (lang.contains("javascript") || lang.contains("typescript")) {
            return JS_ROUTE_OR_HANDLER_MARKER.matcher(content).find()
                    || content.contains("req.")
                    || content.contains("fetch(")
                    || content.contains("axios");
        }
        if ("xml".equals(lang)) {
            return content.contains("<mapper") || content.contains("<select") || content.contains("<update")
                    || content.contains("<security") || content.contains("password");
        }
        return true;
    }

    private static List<Rule> selectRules(String normalizedLang) {
        if (normalizedLang.contains("java") && !normalizedLang.contains("javascript")) {
            return JAVA_RULES;
        }
        if (normalizedLang.contains("javascript") || normalizedLang.contains("typescript") || normalizedLang.contains("vue")) {
            return JS_RULES;
        }
        if (normalizedLang.contains("xml") || normalizedLang.contains("yaml") || normalizedLang.contains("properties")) {
            return XML_RULES;
        }
        if (normalizedLang.contains("html") || normalizedLang.contains("jsp")) {
            List<Rule> combined = new ArrayList<>(JS_RULES);
            combined.addAll(JAVA_RULES);
            return combined;
        }
        return List.of();
    }

    private static boolean isCommentLine(String trimmed) {
        return trimmed.startsWith("//")
                || trimmed.startsWith("/*")
                || trimmed.startsWith("*")
                || trimmed.startsWith("<!--");
    }
}
