package ru.wancheez.b216widgets;

import android.app.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;
import ru.wancheez.b216widgets.WidgetSpec.*;

public final class WidgetActivity extends Activity {
    private Map<String, WidgetSpec> cards;
    private WidgetSpec draft;
    private LinearLayout page;
    private EditText name;
    private GridLayout grid;
    private Block moving;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        list();
    }

    private void page() {
        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(40,24,40,24);
        scroll.addView(page);
        setContentView(scroll);
    }

    private Button button(String text, Runnable click) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextSize(18);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private void list() {
        draft = null;
        page();
        try { cards = WidgetSpec.parse(MusicProvider.widgets(this)); }
        catch (Exception e) { message("Ошибка чтения виджетов"); finish(); return; }
        page.addView(button("＋ Создать виджет", () -> edit(new WidgetSpec())));
        for (WidgetSpec card : cards.values()) {
            LinearLayout row = new LinearLayout(this);
            page.addView(row);
            row.addView(button(card.name, () -> edit(card)), new LinearLayout.LayoutParams(0,-2,1));
            row.addView(button("Дублировать", () -> {
                card.id = new WidgetSpec().id;
                card.name += " · копия";
                edit(card);
            }));
            row.addView(button("Удалить", () -> new AlertDialog.Builder(this)
                    .setMessage("Удалить «" + card.name + "»?").setNegativeButton("Отмена", null)
                    .setPositiveButton("Удалить", (d,i) -> { cards.remove(card.id); save(); }).show()));
        }
        page.addView(button("Назад", this::finish));
    }

    private void message(String text) { Toast.makeText(this, text, Toast.LENGTH_LONG).show(); }

    private void save() {
        try {
            MusicProvider.saveWidgets(this, WidgetSpec.encode(cards.values()));
            message("Каталог карточек обновится после перезапуска лаунчера");
            list();
        } catch (Exception e) { message("Ошибка сохранения"); }
    }

    private void edit(WidgetSpec card) {
        draft = card;
        moving = null;
        page();
        name = new EditText(this);
        name.setSingleLine();
        name.setHint("Название виджета");
        name.setText(card.name);
        page.addView(name);
        grid = new GridLayout(this);
        int width = Math.min(getResources().getDisplayMetrics().widthPixels - 80, CardFrame.dp(this, 682));
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(width, width*330/682);
        size.gravity = Gravity.CENTER_HORIZONTAL;
        page.addView(grid, size);
        draw();
        page.addView(button("Сохранить", () -> {
            card.name = name.getText().toString().trim();
            if (card.name.isEmpty() || card.blocks.isEmpty()) { message("Задайте название и добавьте элемент"); return; }
            try {
                cards = WidgetSpec.parse(MusicProvider.widgets(this));
                cards.put(card.id, card);
                save();
            } catch (Exception e) { message("Ошибка чтения виджетов"); }
        }));
        page.addView(button("Отмена", this::list));
    }

    private void draw() {
        grid.removeAllViews();
        WidgetGrid.setup(grid);
        for (int i = 0; i < 8; i++) {
            int pos = i;
            if (draft.blocks.stream().noneMatch(b -> b != moving && b.covers(pos)))
                grid.addView(button("＋", () -> select(pos)), WidgetGrid.slot(i,1,1));
        }
        for (Block b : draft.blocks) if (b != moving) {
            String title = b.kind.title + (b.label.isEmpty() || b.kind.title.equals(b.label) ? "" : "\n" + b.label);
            grid.addView(button(title, () -> options(b)), WidgetGrid.slot(b.pos,b.width,b.height));
        }
    }

    private void select(int pos) {
        if (moving != null) {
            int previous = moving.pos;
            moving.pos = pos;
            if (!draft.fits(moving)) { moving.pos = previous; message("Недостаточно места"); return; }
            moving = null;
            draw();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Каталог")
                .setItems(new String[]{"Дворники","Климат"}, (d,i) -> catalog(pos, i == 0)).show();
    }

    private void catalog(int pos, boolean wipers) {
        List<Kind> kinds = new ArrayList<>();
        for (Kind k : Kind.values()) if (k.wiper() == wipers) kinds.add(k);
        String[] items = kinds.stream().map(k -> k.title + "   " + k.min + "×1").toArray(String[]::new);
        new AlertDialog.Builder(this).setTitle(wipers ? "Дворники" : "Климат").setItems(items, (d,i) -> {
            Block b = new Block(kinds.get(i), pos);
            if (!draft.fits(b)) { message("Выберите свободное место от левой границы элемента"); return; }
            draft.blocks.add(b);
            draw();
        }).show();
    }

    private void options(Block b) {
        new AlertDialog.Builder(this).setTitle(b.kind.title)
                .setItems(new String[]{"Подпись","Размер","Переместить","Удалить"}, (d,i) -> {
                    if (i == 0) {
                        EditText input = new EditText(this);
                        input.setSingleLine();
                        input.setText(b.label);
                        new AlertDialog.Builder(this).setTitle("Подпись").setView(input)
                                .setPositiveButton("Готово", (a,j) -> { b.label = input.getText().toString().trim(); draw(); }).show();
                    } else if (i == 1) resize(b);
                    else {
                        if (i == 2) { moving = b; message("Выберите левую верхнюю ячейку"); }
                        else draft.blocks.remove(b);
                        draw();
                    }
                }).show();
    }

    private void resize(Block b) {
        List<String> sizes = new ArrayList<>();
        int w = b.width, h = b.height;
        for (b.width = b.kind.min; b.width <= 4; b.width++)
            for (b.height = 1; b.height <= 2; b.height++)
                if (draft.fits(b)) sizes.add(b.width + "×" + b.height);
        b.width = w;
        b.height = h;
        new AlertDialog.Builder(this).setTitle("Размер").setItems(sizes.toArray(new String[0]), (d,i) -> {
            String[] size = sizes.get(i).split("×");
            b.width = Integer.parseInt(size[0]);
            b.height = Integer.parseInt(size[1]);
            draw();
        }).show();
    }

    @Override public void onBackPressed() {
        if (draft == null) finish();
        else if (moving != null) { moving = null; draw(); }
        else list();
    }
}
