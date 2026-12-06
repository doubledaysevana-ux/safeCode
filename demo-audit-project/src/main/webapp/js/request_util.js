// 跨文件导入工具模块（测试 JavaScriptContextEnricher 自动附带引用模块上下文）
export const API_SECRET_TOKEN = 'sk_live_mall_hardcoded_secret_token_987654';

export function initCrossFrameBridge() {
    // 1. postMessage 未校验 event.origin + 动态执行 eval (CWE-346 / CWE-94)
    window.addEventListener('message', function (event) {
        if (event.data && event.data.cmd) {
            eval(event.data.cmd);
        }
    });
}
