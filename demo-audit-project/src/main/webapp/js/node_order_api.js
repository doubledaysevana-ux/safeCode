// Node.js Express 风格订单接口（演示 JWT 未验签、NoSQL 注入、命令注入、路径遍历、原型链污染）
const { exec } = require('child_process');
const fs = require('fs');
const jwt = require('jsonwebtoken');

async function getOrderByToken(req, res, ordersCol) {
    // 1. 使用 jwt.decode() 未校验签名 (CWE-347)
    const payload = jwt.decode(req.headers.authorization);
    if (!payload) {
        return res.status(401).send('Unauthorized');
    }

    // 2. MongoDB / NoSQL 注入 (CWE-943)：直接把 req.body 传入查询条件
    const order = await ordersCol.findOne(req.body);
    return res.json(order);
}

function exportOrderPdf(req, res) {
    // 3. OS 命令注入 (CWE-78)
    exec('wkhtmltopdf ' + req.query.url + ' /tmp/order.pdf', (err) => {
        if (err) {
            return res.status(500).send(err.message);
        }
        // 4. 任意文件读取 / 路径穿越 (CWE-22)
        const data = fs.readFileSync('/var/mall/reports/' + req.query.file, 'utf8');
        return res.send(data);
    });
}

function mergeUserConfig(req, targetConfig) {
    // 5. 原型链污染 (CWE-1321)
    for (const key of Object.keys(req.body)) {
        targetConfig[key] = req.body[key];
    }
    return targetConfig;
}

module.exports = { getOrderByToken, exportOrderPdf, mergeUserConfig };
