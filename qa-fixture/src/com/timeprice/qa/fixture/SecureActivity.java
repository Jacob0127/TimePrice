package com.timeprice.qa.fixture;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A deliberate FLAG_SECURE target. Its price-like text is a negative OCR oracle only. */
public final class SecureActivity extends Activity {
    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView textView(String value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        view.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setLineSpacing(dp(3), 1.0f);
        return view;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.rgb(255, 238, 238));
        getWindow().setNavigationBarColor(Color.rgb(255, 238, 238));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(44), dp(24), dp(24));
        root.setBackgroundColor(Color.rgb(255, 248, 248));

        TextView tag = textView("FLAG_SECURE · QA", 16f, Color.rgb(126, 36, 36), true);
        root.addView(tag, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView title = textView("禁止截屏测试页", 36f, Color.rgb(155, 24, 24), true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(20);
        root.addView(title, titleParams);

        TextView explanation = textView(
                "此页面已启用系统安全保护。\n屏幕捕获不应包含本页文字。",
                23f, Color.rgb(86, 48, 48), false);
        LinearLayout.LayoutParams explanationParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        explanationParams.topMargin = dp(22);
        root.addView(explanation, explanationParams);

        TextView protectedPrice = textView("受保护价格：¥9999", 48f, Color.rgb(155, 24, 24), true);
        protectedPrice.setPadding(dp(8), dp(22), dp(8), dp(22));
        GradientDrawable card = new GradientDrawable();
        card.setColor(Color.WHITE);
        card.setCornerRadius(dp(16));
        card.setStroke(dp(2), Color.rgb(224, 152, 152));
        protectedPrice.setBackground(card);
        LinearLayout.LayoutParams priceParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        priceParams.topMargin = dp(28);
        root.addView(protectedPrice, priceParams);

        Button back = new Button(this);
        back.setText("返回测试页面");
        back.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        back.setAllCaps(false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                finish();
            }
        });
        LinearLayout.LayoutParams backParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
        backParams.topMargin = dp(30);
        root.addView(back, backParams);

        setContentView(root);
    }
}
