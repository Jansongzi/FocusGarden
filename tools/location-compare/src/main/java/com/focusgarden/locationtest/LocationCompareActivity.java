package com.focusgarden.locationtest;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.amap.api.location.AMapLocation;
import com.amap.api.location.AMapLocationClient;
import com.amap.api.location.AMapLocationClientOption;

import java.util.Locale;

public final class LocationCompareActivity extends Activity {
    private static final long TEST_WINDOW_MS = 15_000L;
    private static final int LOCATION_PERMISSION = 10;
    private static final int INK = 0xff222a25;
    private static final int MUTED = 0xff505d54;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Reading systemReading = new Reading();
    private final Reading amapReading = new Reading();
    private final Runnable deadline = () -> finishRound("本轮结束");
    private EditText keyInput;
    private CheckBox amapConsent;
    private TextView progress;
    private TextView systemResult;
    private TextView amapResult;
    private Button startButton;
    private Button stopButton;
    private LocationManager systemManager;
    private LocationListener systemListener;
    private AMapLocationClient amapClient;
    private long startedAt;
    private long startedWall;
    private boolean running;
    private int round;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        systemManager = getSystemService(LocationManager.class);
        var scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(0xfff5f5ef);
        if (Build.VERSION.SDK_INT >= 30) {
            scroll.setOnApplyWindowInsetsListener((view, insets) -> {
                var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        var content = column(20);
        scroll.addView(content);
        addText(content, "松时定位对比", 28, true, INK);
        addText(content, "同一轮采集 15 秒，分别记录首次结果与误差最小的结果。", 15, false, MUTED);
        var setup = card(content, "高德定位");
        keyInput = new EditText(this);
        keyInput.setSingleLine();
        keyInput.setHint("粘贴 Android 平台 SDK Key");
        keyInput.setContentDescription("高德 Android 平台 SDK Key");
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyInput.setSaveEnabled(false);
        keyInput.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        setup.addView(keyInput);
        var packageText = addText(setup, "包名 com.focusgarden.locationtest", 13, false, MUTED);
        packageText.setTextIsSelectable(true);
        amapConsent = new CheckBox(this);
        amapConsent.setText("同意高德隐私政策，允许高德定位");
        setup.addView(amapConsent);
        var privacy = new Button(this, null, android.R.attr.borderlessButtonStyle);
        privacy.setText("查看高德隐私政策");
        privacy.setOnClickListener(view -> {
            var link = new Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.amap.com/pages/privacy/"));
            if (link.resolveActivity(getPackageManager()) != null) startActivity(link);
            else {
                try {
                    startActivity(link);
                } catch (android.content.ActivityNotFoundException ignored) {
                    progress.setText("请在浏览器打开 developer.amap.com/pages/privacy/");
                }
            }
        });
        setup.addView(privacy);
        addText(setup, "高德可能处理设备位置、Wi-Fi 和基站信息以提供定位。留空 Key 可单测系统。", 13, false, MUTED);
        var actions = new LinearLayout(this);
        startButton = new Button(this);
        startButton.setText("开始测试");
        startButton.setOnClickListener(view -> requestComparison());
        actions.addView(startButton, new LinearLayout.LayoutParams(0, -2, 1));
        stopButton = new Button(this);
        stopButton.setText("结束本轮");
        stopButton.setEnabled(false);
        stopButton.setOnClickListener(view -> finishRound("已结束本轮"));
        actions.addView(stopButton, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(actions);
        progress = addText(content, "等待开始", 14, true, MUTED);
        systemResult = addText(card(content, "系统定位"), "等待开始", 15, false, INK);
        amapResult = addText(card(content, "高德定位"), "等待开始", 15, false, INK);
        systemResult.setTextIsSelectable(true);
        amapResult.setTextIsSelectable(true);
        content.setFocusableInTouchMode(true);
        content.requestFocus();
        setContentView(scroll);
    }

    private void requestComparison() {
        if (running) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_PERMISSION);
            return;
        }
        startRound();
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request != LOCATION_PERMISSION) return;
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            startRound();
        } else {
            progress.setText("请在系统权限里允许使用期间获取精确位置。");
        }
    }

    private void startRound() {
        if (running) return;
        String key = keyInput.getText().toString().trim();
        if (!key.isEmpty() && !amapConsent.isChecked()) {
            progress.setText("请阅读并同意高德隐私政策，或清空 Key 单测系统。");
            return;
        }
        var keyboard = getSystemService(InputMethodManager.class);
        keyboard.hideSoftInputFromWindow(keyInput.getWindowToken(), 0);
        keyInput.clearFocus();
        int currentRound = ++round;
        setRunning(true);
        systemReading.reset("等待系统定位回报");
        amapReading.reset(key.isEmpty() ? "未填写 Key，本轮只测试系统定位" : "等待高德定位回报");
        progress.setText("第 " + currentRound + " 轮 · 采集中");
        startedWall = System.currentTimeMillis();
        startedAt = SystemClock.elapsedRealtime();
        main.postDelayed(deadline, TEST_WINDOW_MS);
        startSystem(currentRound);
        if (!key.isEmpty()) startAmap(currentRound, key);
        showResults();
    }

    private void startSystem(int currentRound) {
        if (systemManager == null) {
            systemReading.status = "设备未提供系统定位服务";
            return;
        }
        systemListener = new LocationListener() {
            @Override public void onLocationChanged(Location result) {
                if (!active(currentRound) || !usable(result)) return;
                long capturedAt = result.getElapsedRealtimeNanos() / 1_000_000L;
                long now = SystemClock.elapsedRealtime();
                if (capturedAt < startedAt || capturedAt > now || now - capturedAt > 5_000L) return;
                systemReading.add(now - startedAt, result.getAccuracy(), systemSource(result.getProvider()));
                showResults();
            }

            @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
            @Override public void onProviderEnabled(String provider) {}
            @Override public void onProviderDisabled(String provider) {}
        };
        boolean registered = false;
        for (String provider : systemManager.getProviders(true)) {
            if (!"gps".equals(provider) && !"network".equals(provider) && !"fused".equals(provider)) continue;
            try {
                systemManager.requestLocationUpdates(provider, 0L, 0f, systemListener, main.getLooper());
                registered = true;
            } catch (SecurityException | IllegalArgumentException ignored) {
                // Other enabled providers can still report a result.
            }
        }
        if (!registered) systemReading.status = "无可用来源，请检查系统定位开关与权限";
    }

    private void startAmap(int currentRound, String key) {
        try {
            Context context = getApplicationContext();
            AMapLocationClient.updatePrivacyShow(context, true, true);
            AMapLocationClient.updatePrivacyAgree(context, true);
            AMapLocationClient.setApiKey(key);
            amapClient = new AMapLocationClient(context);
            var options = new AMapLocationClientOption()
                    .setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy)
                    .setLocationCacheEnable(false)
                    .setNeedAddress(false)
                    .setMockEnable(false)
                    .setInterval(1_000L)
                    .setHttpTimeOut(8_000L);
            options.setNoLocReqCgiEnable(false);
            amapClient.setLocationOption(options);
            amapClient.setLocationListener(result -> main.post(() -> onAmapResult(currentRound, result)));
            amapClient.startLocation();
        } catch (Exception error) {
            amapReading.status = "高德 SDK 初始化失败";
        }
    }

    private void onAmapResult(int currentRound, AMapLocation result) {
        if (!active(currentRound) || result == null) return;
        int error = result.getErrorCode();
        if (error != 0) {
            amapReading.status = error == AMapLocation.ERROR_CODE_FAILURE_AUTH
                    ? "鉴权失败 (" + error + ")，请核对 Key、包名及签名 SHA-1"
                    : "高德定位错误 " + error;
            showResults();
            return;
        }
        int source = result.getLocationType();
        if (source == AMapLocation.LOCATION_TYPE_SAME_REQ || source == AMapLocation.LOCATION_TYPE_FIX_CACHE
                || source == AMapLocation.LOCATION_TYPE_LAST_LOCATION_CACHE || result.getTime() < startedWall) {
            if (amapReading.first == null) amapReading.status = "已跳过缓存位置，等待新结果";
            showResults();
            return;
        }
        if (!usable(result) || result.isMock()) return;
        amapReading.add(SystemClock.elapsedRealtime() - startedAt, result.getAccuracy(), amapSource(source));
        showResults();
    }

    private static boolean usable(Location result) {
        if (result == null || !result.hasAccuracy() || !Float.isFinite(result.getAccuracy())
                || result.getAccuracy() <= 0f) return false;
        return Build.VERSION.SDK_INT >= 31 ? !result.isMock() : !result.isFromMockProvider();
    }

    private boolean active(int currentRound) {
        return running && round == currentRound && SystemClock.elapsedRealtime() - startedAt <= TEST_WINDOW_MS;
    }

    private void setRunning(boolean value) {
        running = value;
        startButton.setEnabled(!value);
        stopButton.setEnabled(value);
        keyInput.setEnabled(!value);
        amapConsent.setEnabled(!value);
    }

    private void finishRound(String status) {
        if (!running) return;
        setRunning(false);
        main.removeCallbacks(deadline);
        if (systemListener != null) {
            try {
                systemManager.removeUpdates(systemListener);
            } catch (SecurityException ignored) {
                // Permission can be withdrawn during a test.
            }
            systemListener = null;
        }
        if (amapClient != null) {
            amapClient.onDestroy();
            amapClient = null;
        }
        double duration = Math.min(TEST_WINDOW_MS, SystemClock.elapsedRealtime() - startedAt) / 1_000.0;
        progress.setText(String.format(Locale.ROOT, "第 %d 轮 · %s · %.1f 秒", round, status, duration));
        showResults();
    }

    @Override protected void onPause() {
        finishRound("离开页面，采集已停止");
        super.onPause();
    }

    private void showResults() {
        systemResult.setText(systemReading.summary(running));
        amapResult.setText(amapReading.summary(running));
    }

    private static String systemSource(String provider) {
        if (provider == null) return "系统未注明";
        return switch (provider) {
            case "gps" -> "GPS";
            case "fused" -> "系统融合";
            case "network" -> "系统网络（Wi-Fi／基站未区分）";
            default -> provider;
        };
    }

    private static String amapSource(int source) {
        return switch (source) {
            case AMapLocation.LOCATION_TYPE_GPS -> "GPS";
            case AMapLocation.LOCATION_TYPE_WIFI -> "Wi-Fi";
            case AMapLocation.LOCATION_TYPE_CELL -> "基站";
            case AMapLocation.LOCATION_TYPE_OFFLINE -> "离线定位";
            case AMapLocation.LOCATION_TYPE_AMAP -> "高德融合";
            case AMapLocation.LOCATION_TYPE_NETWORK -> "网络定位";
            case AMapLocation.LOCATION_TYPE_COARSE_LOCATION -> "大致位置";
            case AMapLocation.LOCATION_TYPE_FAST -> "快速定位";
            default -> "高德类型 " + source;
        };
    }

    private LinearLayout column(int padding) {
        var layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pixels = dp(padding);
        layout.setPadding(pixels, pixels, pixels, pixels);
        return layout;
    }

    private LinearLayout card(LinearLayout parent, String title) {
        var layout = column(14);
        var background = new GradientDrawable();
        background.setColor(Color.WHITE);
        background.setCornerRadius(dp(12));
        layout.setBackground(background);
        var params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(12);
        parent.addView(layout, params);
        addText(layout, title, 19, true, INK);
        return layout;
    }

    private TextView addText(LinearLayout parent, String text, int size, boolean bold, int color) {
        var label = new TextView(this);
        label.setText(text);
        label.setTextSize(size);
        label.setTextColor(color);
        label.setLineSpacing(dp(3), 1);
        label.setPadding(0, dp(4), 0, dp(4));
        if (bold) label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(label);
        return label;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private record Sample(long elapsedMs, float accuracy, String source) {
        String format() {
            return String.format(Locale.ROOT, "%.2f 秒 · %.1f 米\n来源：%s", elapsedMs / 1_000.0, accuracy, source);
        }
    }

    private static final class Reading {
        Sample first;
        Sample best;
        String status;
        int count;

        void reset(String status) {
            first = null;
            best = null;
            count = 0;
            this.status = status;
        }

        void add(long elapsedMs, float accuracy, String source) {
            var sample = new Sample(elapsedMs, accuracy, source);
            if (first == null) first = sample;
            if (best == null || accuracy < best.accuracy()) best = sample;
            count++;
            status = null;
        }

        String summary(boolean running) {
            if (first == null) return !running && status.startsWith("等待")
                    ? "本轮未收到有效定位" : status;
            String metrics = "首次   " + first.format() + "\n\n最佳   " + best.format() + "\n\n样本 " + count + " 次";
            return status == null ? metrics : metrics + "\n" + status;
        }
    }
}
