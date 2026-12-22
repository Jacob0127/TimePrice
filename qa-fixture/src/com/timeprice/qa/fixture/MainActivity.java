package com.timeprice.qa.fixture;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Independent QA fixture. This package is never a dependency of the product APK.
 * Navigation labels deliberately omit prices, currency symbols and scene numbers,
 * so the controls themselves are not extra OCR price candidates.
 */
public final class MainActivity extends Activity {
    private static final int MODE_NORMAL = 0;
    private static final int MODE_LOW = 1;
    private static final int MODE_INTERFERENCE = 2;
    private static final int MODE_CONFLICT = 3;
    private static final int MODE_DYNAMIC = 4;

    // Dynamic scene cycles through these values every six seconds.
    private static final String[] DYNAMIC_PRICES = {"680", "100", "199", "1999"};
    private static final long AUTO_INTERVAL_MS = 6000L;

    private static final int COLOR_BG = Color.rgb(243, 247, 248);
    private static final int COLOR_INK = Color.rgb(12, 24, 29);
    private static final int COLOR_MUTED = Color.rgb(68, 86, 94);
    private static final int COLOR_ACCENT = Color.rgb(0, 102, 95);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout priceBox;
    private TextView sceneStatus;
    private TextView productTitle;
    private TextView mainPrice;
    private TextView altPrice;
    private LinearLayout noiseContainer;
    private LinearLayout dynamicControls;
    private Button autoButton;

    private int sceneMode = MODE_NORMAL;
    private int priceIndex = 0;
    private boolean autoEnabled = false;

    private final Runnable rotationRunnable = new Runnable() {
        @Override
        public void run() {
            if (!autoEnabled || sceneMode != MODE_DYNAMIC) {
                return;
            }
            priceIndex = (priceIndex + 1) % DYNAMIC_PRICES.length;
            renderPrice();
            handler.postDelayed(this, AUTO_INTERVAL_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.rgb(225, 237, 238));
        getWindow().setNavigationBarColor(Color.rgb(225, 237, 238));
        buildUi();
        selectScene(MODE_NORMAL);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView textView(String value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setLineSpacing(dp(2), 1.0f);
        view.setTextIsSelectable(false);
        return view;
    }

    private Button button(String label, View.OnClickListener listener) {
        Button control = new Button(this);
        control.setText(label);
        control.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        control.setAllCaps(false);
        control.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        control.setTextColor(Color.rgb(12, 46, 49));
        control.setBackgroundTintList(ColorStateList.valueOf(Color.rgb(214, 231, 232)));
        control.setMinHeight(0);
        control.setMinimumHeight(0);
        control.setPadding(dp(4), 0, dp(4), 0);
        control.setOnClickListener(listener);
        return control;
    }

    private void addControlRow(LinearLayout parent, String[] labels, View.OnClickListener[] listeners) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = dp(8);
        parent.addView(row, rowParams);
        for (int i = 0; i < labels.length; i++) {
            Button control = button(labels[i], listeners[i]);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), 1f);
            params.setMargins(dp(3), 0, dp(3), 0);
            row.addView(control, params);
        }
    }

    private void buildUi() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(COLOR_BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(18), dp(24), dp(18));
        root.setBackgroundColor(COLOR_BG);
        scrollView.addView(root, new ScrollView.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView fixtureLabel = textView("TIMEPRICE · QA FIXTURE", 14f, COLOR_ACCENT, true);
        fixtureLabel.setLetterSpacing(0.08f);
        root.addView(fixtureLabel, matchWrap());

        sceneStatus = textView("场景 A · 普通商品", 19f, COLOR_MUTED, true);
        LinearLayout.LayoutParams sceneParams = matchWrap();
        sceneParams.topMargin = dp(2);
        root.addView(sceneStatus, sceneParams);

        productTitle = textView("商品名称：静音保温杯", 28f, COLOR_INK, true);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(12);
        titleParams.bottomMargin = dp(10);
        root.addView(productTitle, titleParams);

        priceBox = new LinearLayout(this);
        priceBox.setOrientation(LinearLayout.VERTICAL);
        priceBox.setGravity(Gravity.CENTER_HORIZONTAL);
        priceBox.setPadding(dp(10), dp(16), dp(10), dp(16));
        GradientDrawable priceBackground = new GradientDrawable();
        priceBackground.setColor(Color.WHITE);
        priceBackground.setCornerRadius(dp(16));
        priceBackground.setStroke(dp(1), Color.rgb(205, 220, 223));
        priceBox.setBackground(priceBackground);
        root.addView(priceBox, matchWrap());

        mainPrice = textView("到手价：¥680", 56f, COLOR_INK, true);
        mainPrice.setGravity(Gravity.CENTER);
        mainPrice.setIncludeFontPadding(false);
        priceBox.addView(mainPrice, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        altPrice = textView("会员价：¥168", 56f, COLOR_INK, true);
        altPrice.setGravity(Gravity.CENTER);
        altPrice.setIncludeFontPadding(false);
        LinearLayout.LayoutParams altParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        altParams.topMargin = dp(12);
        priceBox.addView(altPrice, altParams);
        altPrice.setVisibility(View.GONE);

        noiseContainer = new LinearLayout(this);
        noiseContainer.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams noiseParams = matchWrap();
        noiseParams.topMargin = dp(10);
        root.addView(noiseContainer, noiseParams);

        dynamicControls = new LinearLayout(this);
        dynamicControls.setOrientation(LinearLayout.HORIZONTAL);
        dynamicControls.setBaselineAligned(false);
        LinearLayout.LayoutParams dynamicParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dynamicParams.topMargin = dp(12);
        root.addView(dynamicControls, dynamicParams);

        Button nextPriceButton = button("切换价格", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                priceIndex = (priceIndex + 1) % DYNAMIC_PRICES.length;
                renderPrice();
                if (autoEnabled) {
                    handler.removeCallbacks(rotationRunnable);
                    handler.postDelayed(rotationRunnable, AUTO_INTERVAL_MS);
                }
            }
        });
        LinearLayout.LayoutParams nextParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        nextParams.setMargins(dp(3), 0, dp(3), 0);
        dynamicControls.addView(nextPriceButton, nextParams);

        autoButton = button("自动轮换：关", new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                toggleAuto();
            }
        });
        LinearLayout.LayoutParams autoParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        autoParams.setMargins(dp(3), 0, dp(3), 0);
        dynamicControls.addView(autoButton, autoParams);

        TextView controlsHint = textView("QA 场景控制", 14f, COLOR_MUTED, true);
        LinearLayout.LayoutParams hintParams = matchWrap();
        hintParams.topMargin = dp(14);
        root.addView(controlsHint, hintParams);

        addControlRow(root,
                new String[]{"普通商品", "低价商品", "混合干扰"},
                new View.OnClickListener[]{
                        new View.OnClickListener() { @Override public void onClick(View v) { selectScene(MODE_NORMAL); } },
                        new View.OnClickListener() { @Override public void onClick(View v) { selectScene(MODE_LOW); } },
                        new View.OnClickListener() { @Override public void onClick(View v) { selectScene(MODE_INTERFERENCE); } }
                });
        addControlRow(root,
                new String[]{"不明确页", "动态变化", "空白页面"},
                new View.OnClickListener[]{
                        new View.OnClickListener() { @Override public void onClick(View v) { selectScene(MODE_CONFLICT); } },
                        new View.OnClickListener() { @Override public void onClick(View v) { selectScene(MODE_DYNAMIC); } },
                        new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, BlankActivity.class)); } }
                });
        addControlRow(root,
                new String[]{"禁止截屏", "重置夹具"},
                new View.OnClickListener[]{
                        new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, SecureActivity.class)); } },
                        new View.OnClickListener() { @Override public void onClick(View v) { selectScene(MODE_NORMAL); } }
                });

        TextView footer = textView("仅用于本地 QA 测试 · 无网络权限", 13f, COLOR_MUTED, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerParams = matchWrap();
        footerParams.topMargin = dp(12);
        root.addView(footer, footerParams);

        setContentView(scrollView);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private void selectScene(int newMode) {
        stopAuto();
        sceneMode = newMode;
        if (sceneMode == MODE_DYNAMIC) {
            priceIndex = 0;
        }
        renderScene();
    }

    private void renderScene() {
        noiseContainer.removeAllViews();
        altPrice.setVisibility(View.GONE);
        mainPrice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 56f);
        dynamicControls.setVisibility(View.GONE);
        switch (sceneMode) {
            case MODE_NORMAL:
                sceneStatus.setText("场景 A · 普通商品");
                mainPrice.setText("到手价：¥680");
                break;
            case MODE_LOW:
                sceneStatus.setText("场景 B · 低价商品");
                mainPrice.setText("到手价：¥100");
                break;
            case MODE_INTERFERENCE:
                sceneStatus.setText("场景 C · 混合页面");
                mainPrice.setText("到手价：¥680");
                addNoise("原价：¥1280", 27f, true);
                addNoise("运费：¥12", 24f, false);
                addNoise("优惠券：满100元减20元", 24f, false);
                addNoise("月销：3000+", 24f, false);
                addNoise("商品编号：123456789012", 22f, false);
                break;
            case MODE_CONFLICT:
                sceneStatus.setText("场景 D · 价格并列");
                mainPrice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 54f);
                mainPrice.setText("活动价：¥199");
                altPrice.setVisibility(View.VISIBLE);
                addNoise("原价：¥299", 27f, true);
                break;
            case MODE_DYNAMIC:
                sceneStatus.setText("场景 E · 动态变化");
                dynamicControls.setVisibility(View.VISIBLE);
                renderPrice();
                updateAutoLabel();
                break;
            default:
                throw new IllegalStateException("Unknown fixture scene: " + sceneMode);
        }
    }

    private void addNoise(String value, float sizeSp, boolean strikeThrough) {
        TextView line = textView(value, sizeSp, COLOR_MUTED, false);
        if (strikeThrough) {
            line.setPaintFlags(line.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        LinearLayout.LayoutParams params = matchWrap();
        params.bottomMargin = dp(2);
        noiseContainer.addView(line, params);
    }

    private void renderPrice() {
        mainPrice.setText("到手价：¥" + DYNAMIC_PRICES[priceIndex]);
    }

    private void toggleAuto() {
        autoEnabled = !autoEnabled;
        handler.removeCallbacks(rotationRunnable);
        if (autoEnabled) {
            handler.postDelayed(rotationRunnable, AUTO_INTERVAL_MS);
        }
        updateAutoLabel();
    }

    private void stopAuto() {
        autoEnabled = false;
        handler.removeCallbacks(rotationRunnable);
        if (autoButton != null) {
            updateAutoLabel();
        }
    }

    private void updateAutoLabel() {
        if (autoButton == null) {
            return;
        }
        autoButton.setText(autoEnabled ? "自动轮换：开" : "自动轮换：关");
        autoButton.setBackgroundTintList(ColorStateList.valueOf(
                autoEnabled ? Color.rgb(250, 214, 165) : Color.rgb(214, 231, 232)));
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(rotationRunnable);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (autoEnabled && sceneMode == MODE_DYNAMIC) {
            handler.removeCallbacks(rotationRunnable);
            handler.postDelayed(rotationRunnable, AUTO_INTERVAL_MS);
        }
    }

    @Override
    protected void onDestroy() {
        stopAuto();
        super.onDestroy();
    }
}
