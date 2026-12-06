# SafeCode AI Security Auditor (IntelliJ IDEA 安全代码审计插件)

SafeCode 是一款面向 **IntelliJ IDEA** 的大模型驱动安全代码审计插件（纯 Java 编写），重点针对 **Java（Spring Boot / Servlet / JDBC / MyBatis）** 与 **JavaScript / TypeScript（Browser DOM / React / Vue / Node.js）** 进行了污点分析与上下文优化。

---

## 核心特性

1. **多大模型灵活接入**：
   - **OpenAI 兼容接口 (API Key)**：一键支持 **DeepSeek、通义千问 Qwen、OpenAI、硅基流动 SiliconFlow、智谱 GLM、Moonshot/Kimi、OneAPI** 等中转或官方服务。
   - **Anthropic Claude 原生接口**（`/v1/messages`）与 **Google Gemini 原生接口**（`generateContent`）。
   - **Ollama 本地私有化模型**：无需 API Key，源码全链路留在本地内网，满足政企保密审计需求。
   - **自定义企业网关**：支持自由配置 Base URL 与任意自定义 HTTP Headers（如网关鉴权 Token）。
   - **API Key 安全加密存储**：通过 IntelliJ 官方 `PasswordSafe` 写入系统密钥链，不以明文保存在 XML 中。
2. **混合静态 + 语义审计引擎**：
   - **静态高危特征预扫描**：自动标注 SQL 注入、命令执行、反序列化、XXE、SSRF、路径遍历、Zip Slip、SpEL、DOM XSS、原型链污染、未验签 `jwt.decode`、弱加密/硬编码密钥等高危 Sink 线索。
   - **跨文件调用链上下文提取**：
     - **Java**：通过 IDEA PSI 自动提取被调用的本地方法实现及关联的 **MyBatis `*Mapper.xml` SQL 语句**。
     - **JavaScript / TypeScript**：自动解析相对路径 `import` / `require` 模块片段。
   - **Source -> Sanitizer -> Sink 污点分析 + 业务逻辑漏洞识别**：兼顾技术注入漏洞与水平越权 (IDOR)、鉴权缺失、并发竞争 (TOCTOU)、金额篡改等语义级漏洞。
3. **流畅的 IDEA 交互体验**：
   - 支持编辑器右键审计**选中代码片段** / **当前文件**，以及项目目录树右键**批量审计目录**（自动跳过 `node_modules` / `build` / `target` 及纯 POJO 低风险文件）。
   - 编辑器行内风险波浪线 + 悬浮原因说明 + `Alt+Enter` **一键应用 AI 修复代码**。
   - 右侧 `SafeCode Audit` 工具面板：风险分级表格、双击源码跳转、原始/修复代码对比、实时运行日志、SHA-256 缓存与 **Markdown 报告导出**。

---

## 构建与安装

### 环境要求
- JDK 17+（已通过 `--release 17` 交叉编译验证）
- 兼容 IntelliJ IDEA **2023.3 ~ 2026.x**

### 方式一：直接下载安装包（推荐）
1. 前往 [GitHub Releases](https://github.com/doubledaysevana-ux/safeCode/releases) 下载最新版本的 `safeCode-x.x.x.zip`。
2. 打开 IntelliJ IDEA -> `Settings`（或 `Preferences`）-> `Plugins`。
3. 点击右上角齿轮图标 ⚙️ -> 选择 `Install Plugin from Disk...`。
4. 选中下载的 `safeCode-*.zip` 并重启 IDEA。

### 方式二：从源码编译打包
在项目根目录执行：

```powershell
# Windows
.\gradlew.bat buildPlugin

# macOS / Linux
./gradlew buildPlugin
```

打包完成后，安装包位于：`build/distributions/safeCode-1.0.0.zip`，随后按上述方式通过 `Install Plugin from Disk...` 安装即可。

### 配置大模型
打开 `Settings -> Tools -> SafeCode AI Security Auditor`：
- **使用在线 API Key**：在“快速厂商预设”中选择 `DeepSeek`、`通义千问 Qwen`、`OpenAI`、`Claude`、`Gemini` 等，填入 API Key 后点击 **测试连接**。
- **使用本地模型（代码不出域）**：先启动本地 `ollama serve`，预设选择 `Ollama 本地服务`（默认 `http://localhost:11434`），点击 **拉取模型列表** 选择本地代码模型即可。

---

## 快速体验

项目内自带了演示漏洞样本文件，安装插件后可直接打开右键选择 `SafeCode AI 安全审计 -> AI 安全审计：当前文件` 进行效果验证：
- [VulnerableUserController.java](samples/VulnerableUserController.java)
- [vulnerable_app.js](samples/vulnerable_app.js)
