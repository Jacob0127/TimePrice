package com.timeprice.qa.fixture;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

/** A light, deliberately text-free screen for the no-price / non-shopping control case. */
public final class BlankActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.rgb(235, 241, 244));
        getWindow().setNavigationBarColor(Color.rgb(235, 241, 244));
        View blank = new View(this);
        blank.setBackgroundColor(Color.rgb(235, 241, 244));
        setContentView(blank);
    }
}
