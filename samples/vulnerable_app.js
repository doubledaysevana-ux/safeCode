// SafeCode 插件安全审计演示样本（故意包含多类常见 JS / Node.js 安全漏洞，请勿用于生产环境）
const { exec } = require('child_process');
const fs = require('fs');
const jwt = require('jsonwebtoken');

// 1. DOM XSS (CWE-79)
function renderWelcomeBanner() {
    const params = new URLSearchParams(window.location.search);
    const nick = params.get('nick') || 'Guest';
    document.getElementById('banner').innerHTML = 'Hello, ' + nick;
}

// 2. 动态代码执行 + 命令注入 (CWE-94 / CWE-78)
function runDiagnostics(req, res) {
    const formula = req.query.formula;
    const calcResult = eval(formula);

    exec('nslookup ' + req.query.domain, (err, stdout) => {
        res.send({ calcResult, stdout });
    });
}

// 3. NoSQL 注入 + 未校验 JWT 签名 (CWE-943 / CWE-347)
async function getOrderDetail(req, res, dbOrders) {
    const payload = jwt.decode(req.headers.authorization);
    if (!payload) {
        return res.status(401).end();
    }
    const order = await dbOrders.findOne(req.body);
    return res.json(order);
}

// 4. 任意文件读取 + 原型链污染 (CWE-22 / CWE-1321)
function loadTemplateAndMerge(req, res) {
    const content = fs.readFileSync('/app/templates/' + req.query.tpl, 'utf8');
    const target = {};
    for (const k of Object.keys(req.body)) {
        target[k] = req.body[k];
    }
    res.send(content);
}
