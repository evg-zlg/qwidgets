package ru.wancheez.b216widgets;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.Toast;
import ru.wancheez.b216widgets.Navigation.Maps;
import ru.wancheez.b216widgets.Navigation.Point;

/** Receives only a button name. App choice and destinations stay in the module's private storage. */
public final class NavigationActivity extends Activity {
    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("navigation", MODE_PRIVATE);
    }

    static boolean installed(Context context, Maps app) {
        return app != null && context.getPackageManager().getLaunchIntentForPackage(app.pkg) != null;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String action = getIntent().getAction();
        SharedPreferences settings = prefs(this);
        Maps app = Maps.find(settings.getString("app", null));
        if (!installed(this, app)) {
            configure("Выберите приложение карт");
        } else if (Navigation.SEARCH.equals(action)) {
            search(app, state);
        } else if (Navigation.OPEN.equals(action)) {
            open(app, null);
        } else if (Navigation.HOME.equals(action) || Navigation.WORK.equals(action)) {
            Point point = Point.parse(settings.getString(action, null));
            if (point == null) configure(Navigation.HOME.equals(action)
                    ? "Укажите точку «Дом»" : "Укажите точку «Работа»");
            else open(app, app.route(point));
        } else finish();
    }

    private EditText query;

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (query != null) out.putString("query", query.getText().toString());
    }

    private void search(Maps app, Bundle state) {
        AlertDialog.Builder builder = new AlertDialog.Builder(new android.view.ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_DayNight));
        query = new EditText(builder.getContext());
        query.setHint("Адрес или название места");
        query.setSingleLine();
        query.setTextSize(22);
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        if (state != null) query.setText(state.getString("query", ""));
        int margin = Math.round(24 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout content = new android.widget.FrameLayout(builder.getContext());
        content.setPadding(margin, margin, margin, 0);
        content.addView(query);
        AlertDialog dialog = builder.setTitle("Поиск места · " + app.label)
                .setView(content)
                .setPositiveButton("Найти", null).setNegativeButton("Отмена", null)
                .setOnDismissListener(d -> finish()).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = query.getText().toString().trim();
            if (text.isEmpty()) { query.setError("Введите запрос"); return; }
            dialog.dismiss();
            open(app, app.search(text));
        });
        query.setOnEditorActionListener((v, id, event) -> {
            if (id != EditorInfo.IME_ACTION_SEARCH) return false;
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        query.requestFocus();
    }

    private void open(Maps app, String link) {
        if (link != null && launch(new Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(app.pkg))) return;
        if (link != null) Toast.makeText(this, "Команда недоступна. Открываю карты", Toast.LENGTH_SHORT).show();
        if (!launch(getPackageManager().getLaunchIntentForPackage(app.pkg))) configure("Выберите доступные карты");
    }

    private boolean launch(Intent intent) {
        if (intent == null) return false;
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    private void configure(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        startActivity(new Intent(this, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }
}
