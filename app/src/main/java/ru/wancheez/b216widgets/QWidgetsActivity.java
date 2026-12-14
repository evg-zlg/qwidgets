package ru.wancheez.b216widgets;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

abstract class QWidgetsActivity extends Activity {
    int bg, surface, ink, muted, accent, tint;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xff0d1826 : 0xffeff3f7;
        surface = dark ? 0xff192839 : 0xffffffff;
        ink = dark ? 0xfff0f5ff : 0xff11253a;
        muted = dark ? 0xffafc0d0 : 0xff506378;
        accent = dark ? 0xff70ead1 : 0xff006857;
        tint = dark ? 0xff153e3d : 0xffd5f5ec;
    }

    final int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }

    final LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    final TextView line(LinearLayout parent, String label, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(label);
        text.setTextColor(color);
        text.setTextSize(size);
        text.setGravity(Gravity.CENTER_VERTICAL);
        text.setPadding(dp(20), dp(12), dp(20), dp(12));
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(6);
        parent.addView(text, params);
        return text;
    }

    final TextView action(LinearLayout parent, String title, boolean selected, View.OnClickListener click) {
        TextView row = line(parent, title, 23, selected ? accent : ink, selected);
        row.setMinHeight(dp(76));
        row.setFocusable(true);
        style(row, selected);
        row.setOnClickListener(click);
        row.setSelected(selected);
        return row;
    }

    final void style(TextView row, boolean selected) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(selected ? tint : surface);
        shape.setCornerRadius(dp(18));
        row.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x335184ab), shape, null));
    }
}
