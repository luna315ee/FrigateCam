package com.example.frigatecam;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final String CHANNEL = "frigate_motion";
    private WebView webView;
    private SharedPreferences prefs;

    private int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density); }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("frigate_cam", MODE_PRIVATE);
        createChannel();
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 100);
        }
        String url = prefs.getString("server_url", "");
        if (url.isEmpty()) showSetup(); else openFrigate(url);
    }

    private TextView text(String value, int size) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(Color.WHITE);
        return t;
    }

    private void showSetup() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(24), dp(42), dp(24), dp(24));
        panel.setBackgroundColor(Color.rgb(15, 20, 31));
        TextView title = text("Frigate Cam", 30);
        title.setTypeface(null, 1);
        panel.addView(title);
        TextView subtitle = text("Connect to your Frigate NVR", 16);
        subtitle.setTextColor(Color.LTGRAY);
        panel.addView(subtitle);
        EditText address = new EditText(this);
        address.setSingleLine(true);
        address.setTextColor(Color.WHITE);
        address.setHintTextColor(Color.GRAY);
        address.setHint("https://your-frigate-host:8971");
        address.setText(prefs.getString("server_url", ""));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1, dp(56));
        ap.topMargin = dp(28);
        panel.addView(address, ap);
        TextView help = text("Enter the Frigate web address. Port 8971 is common for the authenticated Frigate UI. Sign in on the next screen.", 13);
        help.setTextColor(Color.LTGRAY);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(8);
        panel.addView(help, hp);
        Button connect = new Button(this);
        connect.setText("Connect");
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, dp(52));
        cp.topMargin = dp(20);
        panel.addView(connect, cp);
        connect.setOnClickListener(v -> {
            String value = address.getText().toString().trim();
            if (!value.startsWith("https://") && !value.startsWith("http://")) value = "https://" + value;
            while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
            if (value.length() < 12) { address.setError("Enter a valid Frigate address"); return; }
            prefs.edit().putString("server_url", value).apply();
            openFrigate(value);
        });
        setContentView(panel);
    }

    private void openFrigate(String url) {
        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportZoom(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        webView.setBackgroundColor(Color.BLACK);
        webView.addJavascriptInterface(new AndroidBridge(this), "FrigateAndroid");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest request) {
                runOnUiThread(() -> {
                    if (Build.VERSION.SDK_INT >= 23 &&
                        checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 101);
                        return;
                    }
                    request.grant(request.getResources());
                });
            }
        });
        setContentView(webView);
        webView.loadUrl(url);
        webView.postDelayed(this::startEventPolling, 8000);
    }

    private void startEventPolling() {
        if (webView == null) return;
        String script = "(function(){if(window.__frigateCamPoll)return;window.__frigateCamPoll=true;" +
            "let seen=new Set();async function poll(){try{let r=await fetch('/api/events?limit=10',{credentials:'include'});" +
            "if(!r.ok)return;let a=await r.json();if(!Array.isArray(a))return;for(let e of a){" +
            "let id=e.id||e.event_id;if(!id||seen.has(id))continue;seen.add(id);" +
            "if(e.start_time&&Date.now()/1000-e.start_time>180)continue;" +
            "if(window.FrigateAndroid)window.FrigateAndroid.motion(e.label||'Activity',e.camera||'Camera',String(id));" +
            "}}catch(x){}}poll();setInterval(poll,25000);})();";
        webView.evaluateJavascript(script, null);
    }

    public class AndroidBridge {
        private final Context context;
        AndroidBridge(Context c) { context = c; }
        @JavascriptInterface public void motion(String label, String camera, String eventId) {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
                NotificationManager manager = (NotificationManager)getSystemService(NOTIFICATION_SERVICE);
                Intent launch = new Intent(MainActivity.this, MainActivity.class);
                PendingIntent pending = PendingIntent.getActivity(MainActivity.this, 0, launch,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(MainActivity.this, CHANNEL)
                    : new Notification.Builder(MainActivity.this);
                builder.setSmallIcon(android.R.drawable.ic_menu_camera)
                    .setContentTitle("Frigate: " + label)
                    .setContentText("Detected on " + camera)
                    .setAutoCancel(true).setContentIntent(pending);
                manager.notify(eventId.hashCode(), builder.build());
            });
        }
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Frigate motion alerts",
                NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Recent Frigate events while the app is open");
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else showSetup();
    }
}
