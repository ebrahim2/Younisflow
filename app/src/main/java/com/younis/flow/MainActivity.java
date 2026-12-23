package com.younis.flow;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ_PERMISSIONS = 1001;
    private WebView webView;
    private PermissionRequest pendingWebPermission;
    private int pendingMonthsRequest = 0;

    private final BroadcastReceiver liveSmsReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String smsJson = intent.getStringExtra("sms_json");
            if (smsJson != null && webView != null) {
                final String escaped = JSONObject.quote(smsJson);
                runOnUiThread(() -> webView.evaluateJavascript(
                    "if(window.onNativeSmsReceived){window.onNativeSmsReceived(" + escaped + ");}", null
                ));
            }
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                deliverPendingSms();
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(request.getResources());
                    } else {
                        pendingWebPermission = request;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_PERMISSIONS);
                    }
                });
            }
        });

        requestCorePermissions();
        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter filter = new IntentFilter(SmsReceiver.ACTION_BANK_SMS);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(liveSmsReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(liveSmsReceiver, filter);
        }
        deliverPendingSms();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(liveSmsReceiver);
        } catch (Exception ignored) {}
    }

    private void requestCorePermissions() {
        List<String> needed = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_SMS);
        }
        if (checkSelfPermission(Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECEIVE_SMS);
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO);
        }
        if (!needed.isEmpty()) {
            requestPermissions(needed.toArray(new String[0]), REQ_PERMISSIONS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMISSIONS) {
            if (pendingWebPermission != null) {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    pendingWebPermission.grant(pendingWebPermission.getResources());
                } else {
                    pendingWebPermission.deny();
                }
                pendingWebPermission = null;
            }
            if (pendingMonthsRequest > 0 && checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED) {
                int m = pendingMonthsRequest;
                pendingMonthsRequest = 0;
                String json = queryBankSms(m);
                final String escaped = JSONObject.quote(json);
                runOnUiThread(() -> webView.evaluateJavascript(
                    "if(window.onNativeSmsBatch){window.onNativeSmsBatch(" + escaped + ");}", null
                ));
            }
        }
    }

    private void deliverPendingSms() {
        if (webView == null) return;
        SharedPreferences prefs = getSharedPreferences(SmsReceiver.PREFS_NAME, Context.MODE_PRIVATE);
        String pending = prefs.getString(SmsReceiver.KEY_PENDING_SMS, "[]");
        if (!"[]".equals(pending)) {
            prefs.edit().putString(SmsReceiver.KEY_PENDING_SMS, "[]").apply();
            final String escaped = JSONObject.quote(pending);
            runOnUiThread(() -> webView.evaluateJavascript(
                "if(window.onNativeSmsBatch){window.onNativeSmsBatch(" + escaped + ");}", null
            ));
        }
    }

    private String queryBankSms(int monthsBack) {
        JSONArray results = new JSONArray();
        if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            return "{\"error\":\"NO_PERMISSION\"}";
        }
        long cutoff = System.currentTimeMillis() - ((long) monthsBack * 31L * 24L * 60L * 60L * 1000L);
        ContentResolver cr = getContentResolver();
        Uri uri = Uri.parse("content://sms/inbox");
        String[] projection = new String[]{"address", "body", "date"};
        String selection = "date >= ?";
        String[] selectionArgs = new String[]{String.valueOf(cutoff)};

        try (Cursor cursor = cr.query(uri, projection, selection, selectionArgs, "date DESC")) {
            if (cursor != null) {
                int idxAddr = cursor.getColumnIndex("address");
                int idxBody = cursor.getColumnIndex("body");
                int idxDate = cursor.getColumnIndex("date");
                int count = 0;
                while (cursor.moveToNext() && count < 1500) {
                    String sender = idxAddr >= 0 ? cursor.getString(idxAddr) : "";
                    String body = idxBody >= 0 ? cursor.getString(idxBody) : "";
                    long date = idxDate >= 0 ? cursor.getLong(idxDate) : System.currentTimeMillis();
                    if (SmsReceiver.isBankSms(sender, body)) {
                        JSONObject item = new JSONObject();
                        item.put("sender", sender);
                        item.put("body", body);
                        item.put("date", date);
                        results.put(item);
                        count++;
                    }
                }
            }
        } catch (Exception e) {
            return "{\"error\":" + JSONObject.quote(e.getMessage()) + "}";
        }
        return results.toString();
    }

    public class AndroidBridge {
        @JavascriptInterface
        public boolean isNativeApp() { return true; }

        @JavascriptInterface
        public int getAppVersionCode() {
            try {
                PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
                return (int) (Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode);
            } catch (Exception e) { return 1; }
        }

        @JavascriptInterface
        public String getAppVersionName() {
            try {
                PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
                return info.versionName != null ? info.versionName : "1.0";
            } catch (Exception e) { return "1.0"; }
        }

        @JavascriptInterface
        public void openExternalUrl(String url) {
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    startActivity(i);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "تعذر فتح رابط التحديث", Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public boolean hasSmsPermission() {
            return checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public void requestSmsPermission() {
            runOnUiThread(() -> requestCorePermissions());
        }

        @JavascriptInterface
        public String readBankSms(int monthsBack) {
            if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
                pendingMonthsRequest = monthsBack;
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, "يرجى منح صلاحية قراءة الرسائل لسحب رسائل البنك", Toast.LENGTH_LONG).show();
                    requestCorePermissions();
                });
                return "{\"error\":\"REQUESTING_PERMISSION\"}";
            }
            return queryBankSms(monthsBack);
        }

        @JavascriptInterface
        public void showToast(String msg) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show());
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
