package ru.wancheez.b216widgets;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public final class CardLayoutTest {
    private static final String CLIMATE = CardLayout.CLIMATE;
    private static final String WEATHER = CardLayout.WEATHER;
    private static final List<String> STOCK = Arrays.asList("a", Navigation.CARD, "c");
    private static int checks;

    public static void main(String[] args) throws Exception {
        String initial = CardLayout.initialize("", STOCK);
        List<String> all = new ArrayList<>(STOCK);
        all.addAll(Arrays.asList(CLIMATE, WEATHER));
        check(CardLayout.restore(initial, STOCK).equals(all), "default cards");
        permutations(new ArrayList<>(), all);
        JSONArray previous = new JSONArray(initial);
        previous.put(new JSONObject().put("id", "ru.wancheez.b216widgets.MediaCard")
                .put("index", 1).put("before", "a").put("after", Navigation.CARD));
        check(CardLayout.restore(previous.toString(), STOCK).equals(all), "retired music card ignored");

        CardLayout.Saved saved = CardLayout.save(json(Arrays.asList("a", WEATHER, Navigation.CARD, "c")));
        String restarted = CardLayout.initialize(saved.state, STOCK);
        check(CardLayout.restore(restarted, STOCK).equals(Arrays.asList("a", WEATHER, Navigation.CARD, "c")),
                "hidden climate stays hidden");
        check(CardLayout.restore(restarted, Arrays.asList("a", "c")).equals(Arrays.asList("a", WEATHER, "c")),
                "missing right neighbour");
        check(CardLayout.restore(restarted, List.of()).equals(Arrays.asList(WEATHER)), "no native cards");
        List<String> withoutMap = List.of(WEATHER, "a", CLIMATE, "c");
        CardLayout.Saved removed = CardLayout.save(json(withoutMap));
        check(!removed.nativeCards.contains(Navigation.CARD), "hide navigation");
        check(CardLayout.restore(removed.state, List.of("a", "c")).equals(withoutMap), "hidden on restart");
        List<String> readded = List.of(WEATHER, "a", CLIMATE, "c", Navigation.CARD);
        CardLayout.Saved end = CardLayout.save(json(readded));
        check(CardLayout.restore(end.state, List.of("a", "c", Navigation.CARD)).equals(readded),
                "restore navigation at the end");
        String hidden = CardLayout.save(json(STOCK)).state;
        check(CardLayout.restore(CardLayout.initialize(hidden, STOCK), STOCK).equals(STOCK), "hide all");
        check(CardLayout.restore("broken", STOCK).equals(STOCK), "corrupted state");
        try {
            CardLayout.save(json(Arrays.asList(WEATHER, WEATHER)));
            throw new AssertionError("duplicate accepted");
        } catch (IllegalArgumentException expected) {
            checks++;
        }
        System.out.println("CardLayoutTest passed: " + checks + " assertions");
    }

    private static void permutations(List<String> prefix, List<String> remaining) throws Exception {
        if (remaining.isEmpty()) {
            List<String> stock = new ArrayList<>(prefix);
            stock.removeIf(CardLayout::custom);
            CardLayout.Saved saved = CardLayout.save(json(prefix));
            check(CardLayout.restore(saved.state, stock).equals(prefix), "order " + prefix);
            check(new JSONArray(saved.nativeCards).similar(new JSONArray(json(stock))), "native deck " + stock);
            return;
        }
        for (int i = 0; i < remaining.size(); i++) {
            String item = remaining.remove(i);
            prefix.add(item);
            permutations(prefix, remaining);
            prefix.remove(prefix.size() - 1);
            remaining.add(i, item);
        }
    }

    private static String json(List<String> ids) throws Exception {
        JSONArray array = new JSONArray();
        for (String id : ids) array.put(new JSONObject().put("className", id).put("priority", 17));
        return array.toString();
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
