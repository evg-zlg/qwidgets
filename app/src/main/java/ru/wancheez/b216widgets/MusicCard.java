package ru.wancheez.b216widgets;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import ru.wancheez.b216widgets.WidgetSpec.Kind;

/** Legacy media panel backed by the same session and player selection as the grid. */
final class MusicCard extends LinearLayout {
    private static final String EFFECTS = "com.autopai.smart.sound.effect";
    private final boolean preview;

    MusicCard(Context context, boolean preview) {
        super(context);
        this.preview = preview;
        WidgetCaches.install(context);
        setOrientation(VERTICAL);
        setPadding(dp(24), dp(18), dp(24), dp(20));
        GradientDrawable backdrop = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xeb26364f, 0xee172337, 0xf0121d2f});
        backdrop.setCornerRadius(CardFrame.radius(context));
        backdrop.setStroke(dp(1), 0x695c7497);
        setBackground(backdrop);
        setClipToOutline(true);

        LinearLayout header = new LinearLayout(context);
        header.setGravity(Gravity.CENTER_VERTICAL);
        addView(header, new LayoutParams(-1, 0, 1));
        LinearLayout cover = cell(Kind.cover, "");
        cover.setBackground(CardFrame.background(context, 0x263d577d, 0x447d9bca));
        cover.setClipToOutline(true);
        header.addView(cover, new LayoutParams(dp(126), dp(126)));
        LinearLayout captions = new LinearLayout(context);
        captions.setPadding(dp(20), 0, 0, 0);
        captions.setOrientation(VERTICAL);
        header.addView(captions, new LayoutParams(0, -1, 1));
        LinearLayout source = cell(Kind.source, "Выбрать плеер");
        source.setBackground(CardFrame.background(context, 0x55344964, 0x557d9bca));
        captions.addView(source, new LayoutParams(dp(230), dp(52)));
        captions.addView(cell(Kind.track, "Трек и исполнитель"), new LayoutParams(-1, 0, 1));
        if (!preview) {
            cover.setContentDescription("Открыть плеер");
            cover.setOnClickListener(v -> MusicBlocks.openPlayer(context));
        }

        LinearLayout controls = new LinearLayout(context);
        controls.setBaselineAligned(false);
        LayoutParams buttons = new LayoutParams(-1, dp(82));
        buttons.topMargin = dp(12);
        addView(controls, buttons);
        addButton(controls, cell(Kind.prevTrack, "Ⅰ◀"), 1, false);
        addButton(controls, cell(Kind.playPause, "▶"), 1.25f, true);
        addButton(controls, cell(Kind.nextTrack, "▶Ⅰ"), 1, false);
        LinearLayout eq = new LinearLayout(context);
        TextView title = new TextView(context);
        WidgetGrid.styleText(title, "Эквалайзер");
        title.setTextColor(0xfff6f8ff);
        title.setPadding(dp(8), 0, dp(8), 0);
        eq.addView(title, new LayoutParams(-1, -1));
        if (!preview) eq.setOnClickListener(v -> openEqualizer());
        addButton(controls, eq, 1.65f, false);
    }

    private LinearLayout cell(Kind kind, String sample) {
        LinearLayout cell = new LinearLayout(getContext());
        View child;
        if (!preview) child = MusicBlocks.create(cell, kind);
        else if (kind == Kind.cover) {
            ImageView image = new ImageView(getContext());
            image.setImageResource(android.R.drawable.ic_media_play);
            child = image;
        } else {
            TextView label = new TextView(getContext());
            WidgetGrid.styleText(label, sample);
            child = label;
        }
        if (child instanceof TextView) {
            TextView label = (TextView) child;
            label.setTextColor(kind == Kind.source ? 0xffc7dafa : 0xfff6f8ff);
            if (kind == Kind.track) label.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        }
        cell.addView(child, new LayoutParams(-1, -1));
        return cell;
    }

    private void addButton(LinearLayout row, View button, float weight, boolean accent) {
        button.setBackground(CardFrame.background(getContext(), accent ? 0xff466997 : 0x99344964, 0x667d9bca));
        LayoutParams params = new LayoutParams(0, -1, weight);
        if (row.getChildCount() > 0) params.leftMargin = dp(12);
        row.addView(button, params);
    }

    private void openEqualizer() {
        // VehicleCenter's SoundSystemSettingFragment.launchSoundEffect on B216.
        Context context = getContext();
        try {
            Intent intent = context.getPackageManager().getLaunchIntentForPackage(EFFECTS);
            if (intent == null) intent = new Intent().setPackage(EFFECTS);
            intent.setAction(EFFECTS + ".main_activity")
                    .putExtra("bundle_key_tab", "tab_effect")
                    .putExtra("start_by_app", context.getPackageName())
                    .putExtra("task_display_area", "area_left")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (RuntimeException unavailable) {
            Toast.makeText(context, "Настройки звука недоступны", Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) { return CardFrame.dp(getContext(), value); }
}
