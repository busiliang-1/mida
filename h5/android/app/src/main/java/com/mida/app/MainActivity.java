package com.mida.app;

import android.webkit.WebView;

import com.getcapacitor.BridgeActivity;

/**
 * 安卓返回键：优先回退 WebView 历史（hash 路由的上一页），没有可回退才退出 App。
 * 对应验收项「返回键回退」。
 */
public class MainActivity extends BridgeActivity {

    @Override
    public void onBackPressed() {
        WebView webView = getBridge() != null ? getBridge().getWebView() : null;
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }
}
