package com.mannkaval.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Mann Kaval: hosts the bundled web app (app/src/main/assets/www/index.html) in a WebView.
 * The page is served from https://appassets.androidplatform.net so that it has a normal
 * https origin: local storage works and it can call the ThingSpeak API for live readings.
 *
 * It also exposes a small JavaScript bridge, window.MKAndroid, so the page can send an SMS
 * from this phone's SIM to the registered number every time the (simulated or live) NPK
 * sensor reports a measurement.
 */
public class MainActivity extends Activity {

    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private static final String APP_URL = "https://" + ASSET_HOST + "/assets/www/index.html";
    private static final String ACTION_SMS_SENT = "com.mannkaval.app.SMS_SENT";
    private static final int REQ_SMS = 42;

    private WebView webView;
    private BroadcastReceiver smsSentReceiver;
    private int requestCounter = 0;

    /** For each message id: number of SMS parts still waiting for a result, and whether one failed. */
    private final Map<String, int[]> pendingParts = new HashMap<>();

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        setContentView(webView);

        final WebViewAssetLoader assetLoader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);   // keeps crop, limits, language and phone number between launches
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);

        webView.addJavascriptInterface(new SmsBridge(), "MKAndroid");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return assetLoader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (ASSET_HOST.equals(uri.getHost())) {
                    return false;
                }
                // sms: links open the Messages app, other links open the browser
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) {
                    // no app can handle this link
                }
                return true;
            }
        });

        registerSmsSentReceiver();

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(APP_URL);
        }
    }

    // ---------------------------------------------------------------- SMS

    /** Methods callable from JavaScript as window.MKAndroid.*. They run on a background thread. */
    private class SmsBridge {

        @JavascriptInterface
        public boolean hasSmsPermission() {
            return checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public void requestSmsPermission() {
            runOnUiThread(() -> requestPermissions(new String[]{Manifest.permission.SEND_SMS}, REQ_SMS));
        }

        @JavascriptInterface
        public void sendSms(final String id, final String phone, final String text) {
            runOnUiThread(() -> doSendSms(id, phone, text));
        }
    }

    private void doSendSms(String id, String phone, String text) {
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            reportResult(id, false, "SMS permission not granted");
            return;
        }
        if (phone == null || phone.trim().isEmpty()) {
            reportResult(id, false, "No phone number");
            return;
        }
        try {
            SmsManager sms = getSmsManager();
            ArrayList<String> parts = sms.divideMessage(text);
            ArrayList<PendingIntent> sentIntents = new ArrayList<>();
            for (int i = 0; i < parts.size(); i++) {
                Intent intent = new Intent(ACTION_SMS_SENT);
                intent.setPackage(getPackageName());
                intent.putExtra("id", id);
                sentIntents.add(PendingIntent.getBroadcast(this, ++requestCounter, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            }
            pendingParts.put(id, new int[]{parts.size(), 0});
            sms.sendMultipartTextMessage(phone.trim(), null, parts, sentIntents, null);
        } catch (Exception e) {
            pendingParts.remove(id);
            reportResult(id, false, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    @SuppressWarnings("deprecation")
    private SmsManager getSmsManager() {
        if (Build.VERSION.SDK_INT >= 31) {
            SmsManager m = getSystemService(SmsManager.class);
            if (m != null) return m;
        }
        return SmsManager.getDefault();
    }

    private void registerSmsSentReceiver() {
        smsSentReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String id = intent.getStringExtra("id");
                if (id == null) return;
                int[] state = pendingParts.get(id);
                if (state == null) return;
                if (getResultCode() != Activity.RESULT_OK) {
                    state[1] = getResultCode();
                }
                state[0]--;
                if (state[0] <= 0) {
                    pendingParts.remove(id);
                    boolean ok = state[1] == 0;
                    reportResult(id, ok, ok ? "" : describeError(state[1]));
                }
            }
        };
        IntentFilter filter = new IntentFilter(ACTION_SMS_SENT);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(smsSentReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(smsSentReceiver, filter);
        }
    }

    private static String describeError(int code) {
        switch (code) {
            case SmsManager.RESULT_ERROR_NO_SERVICE:
                return "No mobile network. Check signal and SIM.";
            case SmsManager.RESULT_ERROR_RADIO_OFF:
                return "Mobile radio is off (airplane mode?).";
            case SmsManager.RESULT_ERROR_NULL_PDU:
                return "Message could not be encoded.";
            case SmsManager.RESULT_ERROR_GENERIC_FAILURE:
                return "Network refused the SMS. Check SMS balance or pack.";
            default:
                return "SMS failed (code " + code + ").";
        }
    }

    /** Tells the page whether a message went out: window.mkSmsResult(id, ok, detail). */
    private void reportResult(String id, boolean ok, String detail) {
        final String js = "window.mkSmsResult && window.mkSmsResult(" + JSONObject.quote(id) + ","
                + ok + "," + JSONObject.quote(detail == null ? "" : detail) + ")";
        runOnUiThread(() -> webView.evaluateJavascript(js, null));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_SMS) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            webView.evaluateJavascript("window.mkSmsPermission && window.mkSmsPermission(" + granted + ")", null);
        }
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        webView.saveState(outState);
    }

    @Override
    protected void onDestroy() {
        if (smsSentReceiver != null) {
            try {
                unregisterReceiver(smsSentReceiver);
            } catch (Exception ignored) {
                // already unregistered
            }
        }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
