import { initCrossFrameBridge } from './request_util.js';

// 前端商城控制台脚本（演示 DOM XSS、开放重定向、eval 代码执行及跨模块引入分析）
export function bootMallDashboard() {
    initCrossFrameBridge();

    const params = new URLSearchParams(window.location.search);

    // 1. DOM XSS (CWE-79)
    const userNick = params.get('nick') || '游客';
    document.getElementById('welcome-title').innerHTML = '欢迎回来，' + userNick;

    // 2. 任意 URL 重定向 Open Redirect (CWE-601)
    const nextUrl = params.get('redirect');
    if (nextUrl) {
        window.location.href = nextUrl;
    }

    // 3. 动态函数构造执行 (CWE-94)
    const discountRule = params.get('rule');
    if (discountRule) {
        const calcFn = new Function('price', 'return ' + discountRule);
        console.log('Discounted:', calcFn(100));
    }
}
