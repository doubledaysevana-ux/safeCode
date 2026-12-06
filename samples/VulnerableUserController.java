package com.safecode.samples;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * SafeCode 插件安全审计演示样本（故意包含多类常见 Java 安全漏洞，请勿用于生产环境）。
 */
public class VulnerableUserController {

    private static final String ADMIN_JWT_SECRET = "hardcoded_super_secret_123456";

    // 1. SQL 注入 (CWE-89)
    public String findUserByName(Connection conn, String username) throws Exception {
        Statement stmt = conn.createStatement();
        ResultSet rs = stmt.executeQuery("SELECT id, role FROM users WHERE username = '" + username + "'");
        return rs.next() ? rs.getString("role") : null;
    }

    // 2. 系统命令注入 (CWE-78)
    public String pingHost(String host) throws Exception {
        Process process = Runtime.getRuntime().exec("ping -c 1 " + host);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            return reader.readLine();
        }
    }

    // 3. 服务端请求伪造 SSRF (CWE-918)
    public int checkWebhookStatus(String webhookUrl) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(webhookUrl).openConnection();
        return conn.getResponseCode();
    }

    // 4. 任意文件读取 / 路径穿越 (CWE-22)
    public byte[] downloadAvatar(String fileName) throws Exception {
        File file = new File("/var/app/uploads/" + fileName);
        return Files.readAllBytes(file.toPath());
    }

    // 5. 弱哈希算法 MD5 无盐存储密码 (CWE-327)
    public byte[] hashPassword(String rawPassword) throws Exception {
        MessageDigest md = MessageDigest.getInstance("MD5");
        return md.digest(rawPassword.getBytes());
    }
}
