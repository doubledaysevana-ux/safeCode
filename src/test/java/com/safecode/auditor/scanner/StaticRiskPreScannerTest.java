package com.safecode.auditor.scanner;

import com.safecode.auditor.model.StaticRiskHint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaticRiskPreScannerTest {

    @Test
    void detectsJavaHighRiskSinksAndIgnoresComments() {
        String javaCode = """
                package com.example.demo;
                public class UserController {
                    // Runtime.getRuntime().exec("echo ignored comment");
                    public void query(java.sql.Statement st, String userId) throws Exception {
                        st.executeQuery("SELECT * FROM users WHERE id = " + userId);
                        Runtime.getRuntime().exec("ping " + userId);
                        new com.fasterxml.jackson.databind.ObjectMapper().enableDefaultTyping();
                    }
                }
                """;

        List<StaticRiskHint> hints = StaticRiskPreScanner.scan("Java", javaCode);
        assertTrue(hints.stream().anyMatch(h -> h.getRuleId().equals("JAVA_SQLI_JDBC")));
        assertTrue(hints.stream().anyMatch(h -> h.getRuleId().equals("JAVA_CMD_EXEC")));
        assertTrue(hints.stream().anyMatch(h -> h.getRuleId().equals("JAVA_DESER_JACKSON_YAML")));
        // Line 3 comment should not trigger
        assertFalse(hints.stream().anyMatch(h -> h.getLine() == 3));
    }

    @Test
    void detectsJavaScriptSinks() {
        String jsCode = """
                function renderProfile(req, res) {
                    const name = req.query.name;
                    document.getElementById('box').innerHTML = name;
                    eval(req.query.expr);
                    const payload = jwt.decode(req.headers.authorization);
                    res.redirect(req.query.next);
                }
                """;

        List<StaticRiskHint> hints = StaticRiskPreScanner.scan("JavaScript", jsCode);
        assertTrue(hints.stream().anyMatch(h -> h.getRuleId().equals("JS_DOM_XSS")));
        assertTrue(hints.stream().anyMatch(h -> h.getRuleId().equals("JS_CODE_EXEC")));
        assertTrue(hints.stream().anyMatch(h -> h.getRuleId().equals("JS_JWT_DECODE")));
        assertTrue(hints.stream().anyMatch(h -> h.getRuleId().equals("JS_OPEN_REDIRECT")));
    }

    @Test
    void skipsPlainJavaPojoInBatchWorthinessCheck() {
        String pojo = """
                package com.example.dto;
                public class UserDTO {
                    private Long id;
                    private String username;
                    public Long getId() { return id; }
                    public void setId(Long id) { this.id = id; }
                }
                """;
        List<StaticRiskHint> hints = StaticRiskPreScanner.scan("Java", pojo);
        assertTrue(hints.isEmpty());
        assertFalse(StaticRiskPreScanner.hasAuditWorthiness("Java", pojo, hints));

        String controller = "@RestController public class OrderController { public String list() { return \"ok\"; } }";
        assertTrue(StaticRiskPreScanner.hasAuditWorthiness("Java", controller, List.of()));
    }
}
