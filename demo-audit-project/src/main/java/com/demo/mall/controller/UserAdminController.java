package com.demo.mall.controller;

import com.demo.mall.common.GetMapping;
import com.demo.mall.common.PostMapping;
import com.demo.mall.common.RestController;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Random;

/**
 * 用户与系统管理接口（演示常见技术高危漏洞，适合体验单文件审计与 Alt+Enter 一键 AI 修复）。
 */
@RestController("/api/admin")
public class UserAdminController {

    // 1. 硬编码凭证 (CWE-798)
    private static final String JWT_SIGNING_SECRET = "mall_prod_jwt_secret_key_2026";

    // 2. JDBC SQL 注入 (CWE-89)
    public String findUserRole(Connection conn, String username) throws Exception {
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery("SELECT role FROM t_users WHERE username = '" + username + "'");
        return rs.next() ? rs.getString("role") : "GUEST";
    }

    // 3. 系统命令注入 (CWE-78)
    @GetMapping("/diag/ping")
    public String pingDiagnostic(String host) throws Exception {
        Process process = Runtime.getRuntime().exec("ping -n 1 " + host);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            return reader.readLine();
        }
    }

    // 4. 服务端请求伪造 SSRF (CWE-918)
    @GetMapping("/avatar/check")
    public int checkAvatarUrl(String avatarUrl) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(avatarUrl).openConnection();
        conn.setConnectTimeout(3000);
        return conn.getResponseCode();
    }

    // 5. 路径遍历 / 任意文件读取 (CWE-22)
    @GetMapping("/invoice/download")
    public byte[] downloadInvoice(String fileName) throws Exception {
        Path target = Paths.get("/var/mall/invoices/" + fileName);
        return Files.readAllBytes(target);
    }

    // 6. XML 外部实体注入 XXE (CWE-611)
    @PostMapping("/import/xml")
    public String parseOrderXml(String xmlBody) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        DocumentBuilder builder = factory.newDocumentBuilder();
        Document doc = builder.parse(new ByteArrayInputStream(xmlBody.getBytes(StandardCharsets.UTF_8)));
        return doc.getDocumentElement().getNodeName();
    }

    // 7. 弱哈希算法 MD5 与弱伪随机数 (CWE-327 / CWE-330)
    public String generateResetCodeAndHash(String rawPassword) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] digest = md.digest(rawPassword.getBytes(StandardCharsets.UTF_8));
        int resetCode = new Random().nextInt(999999);
        return digest.length + ":" + resetCode;
    }
}
