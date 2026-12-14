package ru.wancheez.b216widgets;

import java.util.*;
import org.json.*;

final class WidgetSpec {
    static final String PREFIX = "ru.wancheez.b216widgets.Widget_";
    enum Kind {
        heatDriver("Подогрев водителя"), ventDriver("Вентиляция водителя"),
        heatPassenger("Подогрев пассажира"), ventPassenger("Вентиляция пассажира"),
        recycle("Рециркуляция"), defrost("Обогрев стекла"), cabin("Салон"),
        sensitivity("Чувствительность", 4), service("Сервисный режим", 2), rain("Осадки", 2);
        final String title;
        final int min;
        Kind(String title) { this(title, 1); }
        Kind(String title, int min) { this.title = title; this.min = min; }
        boolean wiper() { return this == sensitivity || this == service || this == rain; }
    }

    static int controlIndex(String key) {
        int i = Kind.valueOf(key).ordinal();
        if (i >= 6) throw new IllegalArgumentException(key);
        return i;
    }

    static final class Block {
        final Kind kind;
        String label;
        int pos, width, height;
        Block(Kind kind, int pos) {
            this.kind = kind;
            label = kind.title;
            this.pos = pos;
            width = kind.min;
            height = 1;
        }
        boolean covers(int i) {
            return i%4 >= pos%4 && i%4 < pos%4 + width && i/4 >= pos/4 && i/4 < pos/4 + height;
        }
    }

    String id = PREFIX + UUID.randomUUID(), name = "Мой виджет";
    final List<Block> blocks = new ArrayList<>();

    boolean fits(Block b) {
        if (b.pos < 0 || b.pos >= 8 || b.width < b.kind.min || b.width > 4 - b.pos%4
                || b.height < 1 || b.height > 2 - b.pos/4) return false;
        for (Block other : blocks) if (b != other)
            for (int i = 0; i < 8; i++) if (other.covers(i) && b.covers(i)) return false;
        return true;
    }

    static String encode(Collection<WidgetSpec> cards) throws JSONException {
        JSONArray array = new JSONArray();
        for (WidgetSpec card : cards) {
            JSONArray items = new JSONArray();
            for (Block b : card.blocks) items.put(new JSONObject().put("type", b.kind.name())
                    .put("label", b.label).put("pos", b.pos).put("w", b.width).put("h", b.height));
            array.put(new JSONObject().put("id", card.id).put("name", card.name).put("items", items));
        }
        return array.toString();
    }

    static Map<String, WidgetSpec> parse(String json) throws JSONException {
        Map<String, WidgetSpec> result = new LinkedHashMap<>();
        JSONArray cards = new JSONArray(json);
        for (int i = 0; i < cards.length(); i++) {
            JSONObject obj = cards.getJSONObject(i);
            WidgetSpec card = new WidgetSpec();
            card.id = obj.getString("id");
            card.name = obj.getString("name");
            if (!card.id.startsWith(PREFIX) || card.name.trim().isEmpty() || result.put(card.id, card) != null)
                throw new JSONException("Invalid widget");
            UUID.fromString(card.id.substring(PREFIX.length()));
            JSONArray items = obj.getJSONArray("items");
            for (int j = 0; j < items.length(); j++) {
                JSONObject item = items.getJSONObject(j);
                Block b = new Block(Kind.valueOf(item.getString("type")), item.getInt("pos"));
                b.label = item.getString("label");
                b.width = item.getInt("w");
                b.height = item.getInt("h");
                if (!card.fits(b)) throw new JSONException("Invalid grid");
                card.blocks.add(b);
            }
        }
        return result;
    }
}
