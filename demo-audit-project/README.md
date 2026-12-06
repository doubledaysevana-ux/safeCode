# SafeCode 插件测试体验项目 (`demo-mall`)

这是一个零外部依赖的 **Java + MyBatis XML + JavaScript** 安全审计体验项目，专为测试 **SafeCode AI Security Auditor** 插件的各项功能而准备。

---

## 第一步：配置大模型（1 分钟）

1. 打开 IDEA 设置：`File -> Settings -> Tools -> SafeCode AI Security Auditor`
2. 在 **快速厂商预设** 中选择你要用的模型（如 `DeepSeek`、`通义千问 Qwen`、`OpenAI`、`Claude`、`Gemini` 或本地 `Ollama`）
3. 填入你的 API Key（Ollama 本地模型免 Key），点击 **测试连接**，看到绿色成功提示后点击 **OK** 保存。

---

## 第二步：推荐体验的 4 个测试场景

### 场景 1：单文件高危漏洞审计 + 编辑器内 `Alt+Enter` 一键修复
- 打开 [UserAdminController.java](src/main/java/com/demo/mall/controller/UserAdminController.java)
- 在编辑器任意位置右键 -> **SafeCode AI 安全审计 -> AI 安全审计：当前文件**
- 预期效果：
  - 右侧 **SafeCode Audit** 面板列出硬编码密钥、JDBC SQL 注入、命令注入、SSRF、路径遍历、XXE、MD5/Random 弱密码学等问题
  - 编辑器对应行出现红色/黄色波浪线，光标停在风险行按 **`Alt + Enter`** 可直接应用 AI 修复代码，或在右侧 **修复代码对比** 标签页对比后点击 **一键应用修复到源码**

### 场景 2：跨文件调用链 + MyBatis XML SQL 注入 + 越权/并发逻辑漏洞
- 打开 [OrderController.java](src/main/java/com/demo/mall/controller/OrderController.java)
- 右键选择 **AI 安全审计：当前文件**（或选中 `search` 方法右键 **AI 安全审计：选中代码片段**）
- 预期效果：
  - 插件自动通过 Java PSI 追踪到 `OrderService` 以及 [OrderMapper.xml](src/main/resources/mapper/OrderMapper.xml) 中的 `${keyword}` / `${sortField}`，发现隐藏在 XML 中的 SQL 注入
  - 同时识别出水平越权 IDOR (`getOrderDetail`)、垂直越权 (`forceDeleteOrder`)、优惠券并发竞争 TOCTOU (`redeem`) 和金额/数量篡改 (`checkout`)

### 场景 3：JavaScript 前后端与跨模块引用审计
- 打开 [mall_dashboard.js](src/main/webapp/js/mall_dashboard.js) 和 [node_order_api.js](src/main/webapp/js/node_order_api.js)
- 右键选择 **AI 安全审计：当前文件**
- 预期效果：识别 DOM XSS、开放重定向、`new Function`、跨模块 `request_util.js` 的 `postMessage` + `eval`，以及 Node.js 中的 `jwt.decode` 未验签、NoSQL 注入、命令注入、路径穿越与原型链污染

### 场景 4：目录批量审计 + 导出 Markdown 报告
- 在左侧项目树右键点击 `src` 目录 -> **SafeCode：AI 安全审计所选文件/目录**
- 在右侧面板 **运行日志** 标签页可看到批量跳过纯 POJO（`Order.java`），审计完成后可点击工具栏 **导出报告** 生成完整 Markdown 安全审计报告
