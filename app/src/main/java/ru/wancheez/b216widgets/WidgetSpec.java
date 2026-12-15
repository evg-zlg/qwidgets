package ru.wancheez.b216widgets;

import java.util.*;
import org.json.*;

final class WidgetSpec {
    static final String PREFIX = "ru.wancheez.b216widgets.Widget_";
    enum Category {
        WIPERS("Дворники"), CLIMATE("Климат"), APPS("Ярлыки приложений"), TRIP("Текущая поездка"),
        CAR("Автомобиль"), ELECTRIC("Электро"), MUSIC("Музыка"), CLOCK("Часы"), WEATHER("Погода");
        final String title;
        Category(String title) { this.title = title; }
    }

    enum Kind {
        heatDriver("Подогрев водителя"), ventDriver("Вентиляция водителя"),
        heatPassenger("Подогрев пассажира"), ventPassenger("Вентиляция пассажира"),
        recycle("Рециркуляция"), defrost("Обогрев стекла"),
        cabin("Салон", Category.CLIMATE, VehicleReadings.Signal.CABIN),
        sensitivity("Чувствительность", Category.WIPERS, 4, null),
        service("Сервисный режим", Category.WIPERS, 1, null),
        rain("Осадки", Category.WIPERS, 2, VehicleReadings.Signal.RAIN),
        shortcut("Ярлык", Category.APPS, 1, null),
        tripDistance("Пробег", Category.TRIP, VehicleReadings.Signal.DISTANCE),
        tripTime("Время в пути", Category.TRIP, VehicleReadings.Signal.DURATION),
        tripSpeed("Средняя скорость", Category.TRIP, VehicleReadings.Signal.SPEED),
        tripConsumption("Средний расход", Category.TRIP, 2, VehicleReadings.Signal.CONSUMPTION),
        battery("Батарея", Category.ELECTRIC, VehicleReadings.Signal.SOC),
        batteryBar("Шкала батареи", Category.ELECTRIC, 2, VehicleReadings.Signal.SOC),
        range("Запас хода", Category.ELECTRIC, VehicleReadings.Signal.RANGE),
        odometer("Общий пробег", Category.ELECTRIC, VehicleReadings.Signal.ODOMETER),
        outside("На улице", Category.CLIMATE, VehicleReadings.Signal.OUTSIDE),
        setTemp("Температура водителя", Category.CLIMATE, 2, null),
        fan("Вентилятор", Category.CLIMATE, 2, null),
        ac("Кондиционер"), autoAir("Авто"), airPower("Питание климата"),
        leavingLock("Автозакрытие при уходе", Category.CAR, 1, null),
        pmInside("PM2.5 в салоне", Category.CLIMATE, VehicleReadings.Signal.PM_IN),
        pmOutside("PM2.5 на улице", Category.CLIMATE, VehicleReadings.Signal.PM_OUT),
        playPause("Пуск / пауза", Category.MUSIC, 1, null),
        nextTrack("Следующий", Category.MUSIC, 1, null),
        prevTrack("Предыдущий", Category.MUSIC, 1, null),
        cover("Обложка", Category.MUSIC, 1, null),
        track("Трек и исполнитель", Category.MUSIC, 2, null),
        source("Источник", Category.MUSIC, 1, null),
        clock("Часы", Category.CLOCK, 2, null),
        date("Дата", Category.CLOCK, 1, null),
        weekday("День недели", Category.CLOCK, 1, null),
        weather("Погода", Category.WEATHER, 1, null),
        forecast("Прогноз по дням", Category.WEATHER, 4, null),
        hourly("Прогноз по часам", Category.WEATHER, 4, null);

        final String title;
        final Category category;
        final int min;
        final VehicleReadings.Signal signal;
        Kind(String title) { this(title, Category.CLIMATE, 1, null); }
        Kind(String title, Category category, VehicleReadings.Signal signal) {
            this(title, category, 1, signal);
        }
        Kind(String title, Category category, int min, VehicleReadings.Signal signal) {
            this.title = title;
            this.category = category;
            this.min = min;
            this.signal = signal;
        }
    }

    static int controlIndex(String key) {
        int i = Kind.valueOf(key).ordinal();
        if (i >= 6) throw new IllegalArgumentException(key);
        return i;
    }

    static final class Block {
        final Kind kind;
        String label;
        boolean showLabel = true;
        String component;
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

    boolean sameLayout(WidgetSpec other) {
        if (other == null || blocks.size() != other.blocks.size()) return false;
        for (int i = 0; i < blocks.size(); i++) {
            Block a = blocks.get(i), b = other.blocks.get(i);
            if (a.kind != b.kind || a.pos != b.pos || a.width != b.width || a.height != b.height
                    || a.showLabel != b.showLabel || !a.label.equals(b.label)
                    || !Objects.equals(a.component, b.component)) return false;
        }
        return true;
    }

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
            for (Block b : card.blocks) {
                // Older launchers already hide an empty label.
                JSONObject item = new JSONObject().put("type", b.kind.name()).put("component", b.component)
                        .put("label", b.showLabel ? b.label : "").put("pos", b.pos).put("w", b.width).put("h", b.height);
                if (!b.showLabel) item.put("hiddenLabel", b.label);
                items.put(item);
            }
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
                String type = item.getString("type");
                if ("wheelHeat".equals(type)) continue; // Removed block in early drafts.
                Block b = new Block(Kind.valueOf(type), item.getInt("pos"));
                b.label = item.getString("label");
                b.showLabel = !b.label.isEmpty();
                if (!b.showLabel) b.label = item.optString("hiddenLabel", b.kind.title);
                if (b.kind == Kind.shortcut) b.component = item.optString("component", "");
                b.width = item.getInt("w");
                b.height = item.getInt("h");
                if (!card.fits(b)) throw new JSONException("Invalid grid");
                card.blocks.add(b);
            }
        }
        return result;
    }
}
