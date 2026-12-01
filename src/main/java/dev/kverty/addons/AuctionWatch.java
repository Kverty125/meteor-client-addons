package dev.kverty.addons;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.math.BigDecimal;
import java.math.MathContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.widgets.WWidget;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.systems.modules.Module;

public final class AuctionWatch extends Module {
    private record Listing(String id, int count, BigDecimal price) {
        BigDecimal unitPrice() {
            return price.divide(BigDecimal.valueOf(count), MathContext.DECIMAL64);
        }
    }

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private final Setting<Integer> page = settings.getDefaultGroup().add(new IntSetting.Builder()
        .name("page").description("Auction page to fetch.")
        .defaultValue(1).min(1).sliderRange(1, 25).build());
    private final Setting<String> item = settings.getDefaultGroup().add(new StringSetting.Builder()
        .name("item-filter").description("Part of the item ID, such as diamond.")
        .defaultValue("").build());

    public AuctionWatch() {
        super(ExplorationAddon.CATEGORY, "auction-watch", "Reads live DonutSMP auction listings.");
    }

    @Override
    public WWidget getWidget(GuiTheme theme) {
        var list = theme.verticalList();
        var status = list.add(theme.label("DonutSMP public auction")).widget();
        var rows = list.add(theme.verticalList()).widget();
        var refresh = list.add(theme.button("Fetch listings")).widget();
        var loading = new Object() { boolean pending; };
        refresh.action = () -> {
            if (loading.pending) return;
            String key = System.getenv("DONUTSMP_API_KEY");
            if (key == null || key.isBlank()) {
                status.set("Set DONUTSMP_API_KEY before starting Minecraft.");
                return;
            }

            String filter = item.get().strip().toLowerCase(java.util.Locale.ROOT);
            var request = HttpRequest.newBuilder(URI.create("https://api.donutsmp.net/v1/auction/list/" + page.get()))
                .header("Authorization", "Bearer " + key.strip())
                .timeout(Duration.ofSeconds(12)).GET().build();

            loading.pending = true;
            rows.clear();
            status.set("Loading...");
            client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, failure) ->
                mc.execute(() -> {
                    try {
                        if (failure != null) {
                            status.set("Could not reach DonutSMP.");
                        } else if (response.statusCode() != 200) {
                            status.set("DonutSMP HTTP " + response.statusCode());
                        } else {
                            List<Listing> listings = parse(response.body(), filter);
                            status.set(listings.size() + " matches | stack price / unit price");
                            listings.stream().limit(8).forEach(lot ->
                                rows.add(theme.label(lot.id() + " x" + lot.count() + " | "
                                    + compact(lot.price()) + " / " + compact(lot.unitPrice()))));
                        }
                    } catch (RuntimeException error) {
                        status.set("Invalid auction response.");
                    } finally {
                        loading.pending = false;
                    }
                }));
        };
        return list;
    }

    private static List<Listing> parse(String json, String filter) {
        var entries = JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("result");
        List<Listing> rows = new ArrayList<>();
        for (var entry : entries) {
            JsonObject data = entry.getAsJsonObject();
            JsonObject stack = data.getAsJsonObject("item");
            String id = stack.get("id").getAsString();
            int count = stack.get("count").getAsInt();
            BigDecimal price = data.get("price").getAsBigDecimal();
            if (count > 0 && price.signum() >= 0 && id.toLowerCase(java.util.Locale.ROOT).contains(filter)) {
                rows.add(new Listing(id, count, price));
            }
        }
        rows.sort(Comparator.comparing(Listing::unitPrice));
        return rows;
    }

    private static String compact(BigDecimal price) {
        return price.setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
