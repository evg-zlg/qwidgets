package ru.wancheez.b216widgets;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Q05 0.41 MediaCard, retaining the existing B216 music slot and launcher skin. */
final class MusicCard extends FrameLayout {
    private final boolean preview;
    private final SharedPreferences preferences;
    private final TextView[] tabs = new TextView[2];
    private final LinearLayout segment;
    private RadioCard active;
    private CardSkin skin;
    private int selected = -1;

    MusicCard(Context context, boolean preview) {
        super(context);
        this.preview = preview;
        WidgetCaches.install(context);
        preferences = context.getSharedPreferences("q05_media_card", Context.MODE_PRIVATE);
        segment = new LinearLayout(context);
        segment.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < tabs.length; i++) {
            final int source = i;
            TextView tab = new TextView(context);
            tab.setText(i == 0 ? "Радио" : "Музыка");
            tab.setTextSize(18);
            tab.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            tab.setGravity(Gravity.CENTER);
            if (!preview) tab.setOnClickListener(view -> select(source));
            tabs[i] = tab;
            segment.addView(tab, new LinearLayout.LayoutParams(dp(91), dp(46)));
        }
        select(preferences.getBoolean("music", false) ? 1 : 0);
    }

    private void select(int source) {
        if (selected == source) return;
        // Only the visible source owns a session listener and a browser connection.
        if (active != null) {
            active.setSourceSelector(null);
            removeView(active);
            if (!preview) preferences.edit().putBoolean("music", source == 1).apply();
        }
        selected = source;
        active = new RadioCard(getContext(), preview, source == 1);
        active.setSourceSelector(segment);
        if (skin != null) applySkin(skin);
        addView(active, new LayoutParams(-1, -1));
    }

    void applySkin(CardSkin skin) {
        this.skin = skin;
        segment.setBackground(surface(skin.mode.button, 20));
        for (int i = 0; i < tabs.length; i++) {
            boolean current = selected == i;
            tabs[i].setSelected(current);
            tabs[i].setTextColor(current ? skin.text : skin.mode.status);
            tabs[i].setBackground(current ? surface(skin.accent, 16) : null);
        }
        active.applySkin(skin);
    }

    private GradientDrawable surface(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        shape.setStroke(dp(1), skin.outline);
        return shape;
    }

    private int dp(int value) { return CardFrame.dp(getContext(), value); }
}
