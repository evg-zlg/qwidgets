package ru.wancheez.b216widgets;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

final class VehicleSwitchView extends FrameLayout {
    private final boolean leavingLock;
    private final Track track;
    private ClimateTheme theme = ClimateTheme.NIGHT;

    VehicleSwitchView(Context context, boolean leavingLock) {
        super(context);
        this.leavingLock = leavingLock;
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(6), 0, 0);
        addView(row, new LayoutParams(-1, -1));

        track = new Track(context);
        row.addView(track, new LinearLayout.LayoutParams(0, dp(58), 1));

        update(null, false);
    }

    void applyTheme(ClimateTheme colors) {
        theme = colors;
        track.invalidate();
    }

    void addStockView(View source) {
        // Keep the stock switch measured and attached, with no input from the visible hierarchy.
        FrameLayout stock = new FrameLayout(getContext()) {
            @Override public boolean dispatchTouchEvent(MotionEvent event) { return false; }
        };
        stock.setAlpha(0f);
        stock.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        stock.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        // Preserve the native row's measuring space even in a one-column tile.
        stock.addView(source, new LayoutParams(dp(320), -2));
        addView(stock, 0, new LayoutParams(-1, -1));
    }

    void onToggle(Runnable action) {
        track.setFocusable(true);
        track.setOnClickListener(view -> action.run());
    }

    void update(Boolean confirmed, boolean enabled) {
        if (java.util.Objects.equals(track.confirmed, confirmed) && track.isEnabled() == enabled) return;
        track.confirmed = confirmed;
        track.setEnabled(enabled);
        String label = leavingLock ? WidgetSpec.Kind.leavingLock.title : WidgetSpec.Kind.service.title;
        track.setContentDescription(label + ", " + track.status());
        track.invalidate();
    }

    private int dp(int value) { return CardFrame.dp(getContext(), value); }

    private final class Track extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path windshield = new Path();
        private Boolean confirmed;

        Track(Context context) { super(context); }

        private String status() {
            if (confirmed == null) return "Нет данных";
            return confirmed ? "Вкл." : "Выкл.";
        }

        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setClassName("android.widget.Switch");
            info.setCheckable(confirmed != null);
            info.setChecked(Boolean.TRUE.equals(confirmed));
        }

        @Override protected void onDraw(Canvas canvas) {
            float width = getWidth(), height = getHeight();
            boolean on = Boolean.TRUE.equals(confirmed);
            float center = height / 2;
            float radius = Math.min(center - dp(5), width * .22f);
            if (radius <= 0) return;
            paint.setStyle(Paint.Style.FILL);
            boolean day = theme == ClimateTheme.DAY;
            int accent = day ? 0xff994800 : 0xffffbc3d;
            paint.setColor(on ? (day ? 0xffffebce : 0xff433317) : theme.panel);
            canvas.drawRoundRect(1, 1, width - 1, height - 1, center, center, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1));
            paint.setColor(on ? accent : theme.outline);
            canvas.drawRoundRect(1, 1, width - 1, height - 1, center, center, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(isEnabled() ? theme.text : theme.status);
            paint.setTextAlign(Paint.Align.CENTER);
            float offset = confirmed == null ? 0 : radius + dp(5);
            paint.setTextSize(dp(22));
            String text = status();
            float available = width - 2 * offset - dp(12);
            if (available <= 0) return;
            paint.setTextSize(paint.getTextSize() * Math.min(1f, available / paint.measureText(text)));
            canvas.drawText(text, width / 2 + (on ? -offset : offset),
                    center - (paint.ascent() + paint.descent()) / 2, paint);
            if (confirmed == null) return;

            float x = on ? width - offset : offset;
            paint.setColor(on ? accent : theme.text);
            canvas.drawCircle(x, center, radius, paint);
            if (leavingLock) drawLock(canvas, x, center, radius * .48f, on);
            else drawWindshield(canvas, x, center, radius * .62f);
        }

        private void drawLock(Canvas canvas, float x, float y, float size, boolean locked) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(theme == ClimateTheme.DAY ? 0xffffffff : 0xff142132);
            paint.setStrokeWidth(dp(2));
            canvas.drawRoundRect(x - size, y, x + size, y + size, size / 5, size / 5, paint);
            float left = x - size * .6f, right = x + size * .6f;
            canvas.drawArc(left, y - size, right, y + size * .2f, 180, 180, false, paint);
            canvas.drawLine(left, y - size * .4f, left, y, paint);
            if (locked) canvas.drawLine(right, y - size * .4f, right, y, paint);
        }

        private void drawWindshield(Canvas canvas, float x, float y, float size) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(theme == ClimateTheme.DAY ? 0xffffffff : 0xff142132);
            paint.setStrokeWidth(dp(2));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            windshield.reset();
            windshield.moveTo(x - size, y - size * .22f);
            windshield.quadTo(x, y - size * .82f, x + size, y - size * .22f);
            windshield.lineTo(x + size * .61f, y + size * .52f);
            windshield.quadTo(x, y + size * .26f, x - size * .61f, y + size * .52f);
            windshield.close();
            canvas.drawPath(windshield, paint);
            canvas.drawLine(x + size * .04f, y + size * .62f, x + size * .41f, y - size * .14f, paint);
        }
    }
}
