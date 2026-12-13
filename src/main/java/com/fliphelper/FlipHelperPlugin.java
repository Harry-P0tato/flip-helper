package com.fliphelper;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.inject.Provides;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.Item;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.GrandExchangeOfferChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.game.ItemManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.overlay.OverlayManager;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

@Slf4j
@PluginDescriptor(name = "Flip Helper", description = "GE flip suggestions, risk scores, offer tracking and profit from OSRS Wiki prices")
public class FlipHelperPlugin extends Plugin
{
    private static final String GROUP = "fliphelper";
    private static final String API = "https://prices.runescape.wiki/api/v1/osrs/";
    // The Wiki asks for a descriptive User-Agent with a way to contact you.
    private static final String AGENT = "flip-helper RuneLite plugin (contact: https://github.com/Harry-P0tato/flip-helper)";
    private static final int CANDIDATES = 40;
    private static final long SERIES_TTL_MS = 15 * 60 * 1000L;
    private static final int INVENTORY_CONTAINER = 93;
    private static final int COINS = 995;
    private static final int PLATINUM_TOKENS = 13204;

    @Inject private OkHttpClient http;
    @Inject private Gson gson;
    @Inject private ScheduledExecutorService executor;
    @Inject private ClientToolbar toolbar;
    @Inject private FlipHelperConfig config;
    @Inject private ItemManager itemManager;
    @Inject private ConfigManager configManager;
    @Inject private Client client;
    @Inject private ClientThread clientThread;
    @Inject private Notifier notifier;
    @Inject private OverlayManager overlayManager;

    private final Map<Integer, Series> cache = new ConcurrentHashMap<>();
    private final Map<Integer, Risk> riskById = new ConcurrentHashMap<>();
    private final AtomicBoolean busy = new AtomicBoolean();
    private final TradeLog tradeLog = new TradeLog();
    private final LimitTracker limits = new LimitTracker();
    private final Tracker tracker = new Tracker();

    private volatile JsonObject latestPrices;
    private volatile Map<Integer, JsonObject> mappingById = Collections.emptyMap();
    private volatile long invCash;
    private volatile boolean syncing;
    private volatile long sessionStart;
    private int syncTicks;

    private FlipHelperPanel panel;
    private NavigationButton button;
    private GeOverlay overlay;
    private ScheduledFuture<?> task;
    private ScheduledFuture<?> watchTask;
    private JsonArray mapping;

    private static class Series
    {
        final JsonArray data;
        final long fetched = System.currentTimeMillis();

        Series(JsonArray data)
        {
            this.data = data;
        }
    }

    @Provides
    FlipHelperConfig provideConfig(ConfigManager manager)
    {
        return manager.getConfig(FlipHelperConfig.class);
    }

    @Override
    protected void startUp()
    {
        sessionStart = System.currentTimeMillis();
        loadSaved();

        panel = new FlipHelperPanel(itemManager, () -> executor.execute(this::refresh),
            () ->
            {
                sessionStart = System.currentTimeMillis();
                publishProfit();
            },
            config.minProfit(), config.maxRisk(),
            (min, risk) ->
            {
                configManager.setConfiguration(GROUP, "minProfit", min);
                configManager.setConfiguration(GROUP, "maxRisk", risk);
            });

        BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = icon.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xFF, 0x98, 0x1F));
        g.fillOval(0, 0, 16, 16);
        g.setColor(new Color(0xB3, 0x62, 0x00));
        g.setStroke(new BasicStroke(1.5f));
        g.drawOval(2, 2, 11, 11);
        g.dispose();
        button = NavigationButton.builder().tooltip("Flip Helper").icon(icon).panel(panel).build();
        toolbar.addNavigation(button);

        overlay = new GeOverlay(this, client, config);
        overlayManager.add(overlay);

        clientThread.invoke(this::baseline);
        publishProfit();
        task = executor.scheduleWithFixedDelay(this::refresh, 0, 60, TimeUnit.SECONDS);
        watchTask = executor.scheduleWithFixedDelay(this::watch, 5, 30, TimeUnit.SECONDS);
    }

    @Override
    protected void shutDown()
    {
        task.cancel(false);
        watchTask.cancel(false);
        toolbar.removeNavigation(button);
        overlayManager.remove(overlay);
        save();
    }

    // ---------------------------------------------------------------- saved data

    private void loadSaved()
    {
        try
        {
            String trades = configManager.getConfiguration(GROUP, "trades");
            if (trades != null && !trades.isEmpty())
            {
                tradeLog.load(trades, gson);
            }
            String saved = configManager.getConfiguration(GROUP, "limits");
            if (saved != null && !saved.isEmpty())
            {
                limits.load(saved, gson);
            }
        }
        catch (Exception e)
        {
            log.warn("Could not load saved trades", e);
        }
    }

    private void save()
    {
        try
        {
            configManager.setConfiguration(GROUP, "trades", tradeLog.toJson(gson));
            configManager.setConfiguration(GROUP, "limits", limits.toJson(gson, System.currentTimeMillis()));
        }
        catch (Exception e)
        {
            log.warn("Could not save trades", e);
        }
    }

    // ---------------------------------------------------------------- game events

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        GameState state = event.getGameState();
        if (state == GameState.LOGGING_IN || state == GameState.HOPPING || state == GameState.LOGIN_SCREEN)
        {
            syncing = true;
            syncTicks = 0;
            tracker.clearAll();
            invCash = 0;
        }
    }

    @Subscribe
    public void onGameTick(GameTick tick)
    {
        if (syncing && ++syncTicks >= 3)
        {
            syncing = false;
            publishOffers();
        }
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event)
    {
        if (event.getContainerId() != INVENTORY_CONTAINER)
        {
            return;
        }
        long cash = 0;
        for (Item item : event.getItemContainer().getItems())
        {
            if (item.getId() == COINS)
            {
                cash += item.getQuantity();
            }
            else if (item.getId() == PLATINUM_TOKENS)
            {
                cash += 1000L * item.getQuantity();
            }
        }
        invCash = cash;
    }

    @Subscribe
    public void onGrandExchangeOfferChanged(GrandExchangeOfferChanged event)
    {
        applyOffer(event.getSlot(), event.getOffer(), syncing);
        publishOffers();
    }

    /** Runs on the client thread at startup to learn about offers that were already open. */
    private void baseline()
    {
        if (client.getGameState() != GameState.LOGGED_IN)
        {
            return;
        }
        GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
        if (offers == null)
        {
            return;
        }
        for (int i = 0; i < offers.length; i++)
        {
            if (offers[i] != null)
            {
                applyOffer(i, offers[i], true);
            }
        }
        publishOffers();
    }

    private void applyOffer(int slot, GrandExchangeOffer offer, boolean baseline)
    {
        GrandExchangeOfferState state = offer.getState();
        if (state == GrandExchangeOfferState.EMPTY || offer.getItemId() == 0)
        {
            tracker.clear(slot);
            return;
        }
        boolean buy = state == GrandExchangeOfferState.BUYING || state == GrandExchangeOfferState.BOUGHT
            || state == GrandExchangeOfferState.CANCELLED_BUY;
        boolean done = state == GrandExchangeOfferState.BOUGHT || state == GrandExchangeOfferState.SOLD;
        boolean cancelled = state == GrandExchangeOfferState.CANCELLED_BUY || state == GrandExchangeOfferState.CANCELLED_SELL;
        String name = itemManager.getItemComposition(offer.getItemId()).getName();
        long now = System.currentTimeMillis();
        boolean newlyDone = done && !baseline && !tracker.isDone(slot);

        Tracker.Fill fill = tracker.update(slot, offer.getItemId(), name, buy, offer.getPrice(), offer.getTotalQuantity(),
            offer.getQuantitySold(), offer.getSpent(), done, cancelled, baseline, now);
        if (fill != null)
        {
            tradeLog.add(new Trade(fill.itemId, fill.name, fill.buy, fill.qty, fill.price, now));
            if (fill.buy)
            {
                limits.onBuy(fill.itemId, fill.qty, now);
            }
            executor.execute(() ->
            {
                save();
                publishProfit();
            });
        }
        if (newlyDone && config.notifyOffers())
        {
            notifier.notify(String.format("Flip Helper: %s %,d x %s complete", buy ? "bought" : "sold",
                offer.getTotalQuantity(), name));
        }
    }

    // ---------------------------------------------------------------- Wiki prices

    private <T> T get(String path, Class<T> type) throws IOException
    {
        Request request = new Request.Builder().url(API + path).header("User-Agent", AGENT).build();
        try (Response response = http.newCall(request).execute())
        {
            if (!response.isSuccessful() || response.body() == null)
            {
                throw new IOException("HTTP " + response.code());
            }
            return gson.fromJson(response.body().charStream(), type);
        }
    }

    static long num(JsonObject o, String key)
    {
        JsonElement e = o == null ? null : o.get(key);
        return e == null || e.isJsonNull() ? 0 : e.getAsLong();
    }

    static long tax(long price, boolean exempt)
    {
        return exempt || price < 50 ? 0 : Math.min(price / 50, 5_000_000);
    }

    private static double mid(JsonObject o)
    {
        long high = num(o, "avgHighPrice");
        long low = num(o, "avgLowPrice");
        return high > 0 && low > 0 ? (high + low) / 2.0 : 0;
    }

    private static long volume(JsonObject o)
    {
        return Math.min(num(o, "highPriceVolume"), num(o, "lowPriceVolume"));
    }

    static String duration(long ms)
    {
        long minutes = Math.max(1, ms / 60_000);
        return minutes >= 60 ? (minutes / 60) + "h " + (minutes % 60) + "m" : minutes + "m";
    }

    private Set<String> exemptNames()
    {
        Set<String> exempt = new HashSet<>();
        for (String name : config.exempt().split(","))
        {
            exempt.add(name.trim().toLowerCase());
        }
        return exempt;
    }

    private long cash()
    {
        return config.autoCash() && invCash > 0 ? invCash : config.cash();
    }

    private JsonArray series(int id) throws IOException, InterruptedException
    {
        Series cached = cache.get(id);
        if (cached != null && System.currentTimeMillis() - cached.fetched < SERIES_TTL_MS)
        {
            return cached.data;
        }
        Thread.sleep(120); // be gentle with the Wiki API
        JsonArray data = get("timeseries?timestep=1h&id=" + id, JsonObject.class).getAsJsonArray("data");
        cache.put(id, new Series(data));
        return data;
    }

    private void refresh()
    {
        if (!busy.compareAndSet(false, true))
        {
            return;
        }
        try
        {
            run();
        }
        finally
        {
            busy.set(false);
        }
    }

    private void publishFlips(List<Flip> flips, boolean scoring)
    {
        List<Flip> copy = new ArrayList<>(flips);
        long cash = cash();
        boolean fromInventory = config.autoCash() && invCash > 0;
        int total = slotCount();
        int free = Math.max(0, total - tracker.activeCount());
        int limit = config.results();
        SwingUtilities.invokeLater(() -> panel.setFlips(copy, cash, fromInventory, free, total, limit, scoring));
    }

    private void run()
    {
        try
        {
            if (mapping == null)
            {
                mapping = get("mapping", JsonArray.class);
                Map<Integer, JsonObject> byId = new HashMap<>();
                for (JsonElement element : mapping)
                {
                    JsonObject item = element.getAsJsonObject();
                    byId.put(item.get("id").getAsInt(), item);
                }
                mappingById = byId;
            }
            JsonObject latest = get("latest", JsonObject.class).getAsJsonObject("data");
            latestPrices = latest;
            JsonObject recent = get("5m", JsonObject.class).getAsJsonObject("data");
            JsonObject hour = get("1h", JsonObject.class).getAsJsonObject("data");
            JsonObject day = get("24h", JsonObject.class).getAsJsonObject("data");

            Set<String> exempt = exemptNames();
            long now = System.currentTimeMillis();
            long nowSec = now / 1000;
            long maxAge = config.maxAge() * 60L;
            long cash = cash();
            long budget = cash * Math.max(1, Math.min(100, config.maxItemShare())) / 100;
            List<Flip> flips = new ArrayList<>();

            for (JsonElement element : mapping)
            {
                JsonObject item = element.getAsJsonObject();
                int itemId = item.get("id").getAsInt();
                String id = String.valueOf(itemId);
                String name = item.get("name").getAsString();
                JsonObject price = latest.getAsJsonObject(id);
                JsonObject h = hour.getAsJsonObject(id);
                long buy = num(price, "low");
                long sell = num(price, "high");
                long limit = num(item, "limit");
                long vol = volume(h);
                if (buy <= 0 || sell <= 0 || limit <= 0 || vol < config.minVolume()
                    || nowSec - num(price, "lowTime") > maxAge || nowSec - num(price, "highTime") > maxAge)
                {
                    continue;
                }

                boolean free = exempt.contains(name.toLowerCase());
                long margin = sell - tax(sell, free) - buy;
                double roi = 100.0 * margin / buy;
                long limitLeft = limits.remaining(itemId, limit, now);
                // Size by your per-item budget, what is left of the buy limit and 10% of hourly volume
                long qty = Math.min(Math.min(limitLeft, budget / buy), Math.max(1, vol / 10));
                if (margin <= 0 || roi > config.maxRoi() || qty <= 0)
                {
                    continue;
                }

                double m5 = mid(recent.getAsJsonObject(id));
                double m1 = mid(h);
                Flip.Trend trend = Flip.Trend.UNKNOWN;
                if (m5 > 0 && m1 > 0)
                {
                    double change = (m5 - m1) / m1;
                    trend = change > 0.01 ? Flip.Trend.RISING : change < -0.01 ? Flip.Trend.FALLING : Flip.Trend.FLAT;
                }
                if (config.hideFalling() && trend == Flip.Trend.FALLING)
                {
                    continue;
                }

                long avgSell = num(h, "avgHighPrice");
                long avgMargin = avgSell - tax(avgSell, free) - num(h, "avgLowPrice");
                List<String> warnings = new ArrayList<>();
                long dayVol = volume(day.getAsJsonObject(id));
                if (dayVol > 0 && vol > 2 * dayVol / 24)
                {
                    warnings.add("Volume spike");
                }
                if (avgMargin > 0 && margin < avgMargin * 0.7)
                {
                    warnings.add("Margin shrinking");
                }

                // Rough gp per hour: you can capture about 20% of an hour's volume, a flip needs a buy and a sell,
                // and the 4 hour buy limit caps how many you can buy per hour.
                double fillRate = Math.max(1, 0.2 * vol);
                double cycleHours = Math.max(1.0, 2.0 * qty / fillRate);
                double gpPerHour = margin * Math.min(qty / cycleHours, limit / 4.0);
                boolean tracked = limits.tracked(itemId, now);
                flips.add(new Flip(itemId, name, buy, sell, qty, margin, roi, trend, warnings, free, gpPerHour,
                    tracked ? limitLeft : -1, tracked ? limits.resetMs(itemId, now) : 0));
            }

            flips.sort(Comparator.comparingDouble((Flip f) -> f.gpPerHour).reversed());
            List<Flip> top = new ArrayList<>(flips.subList(0, Math.min(CANDIDATES, flips.size())));
            for (Flip f : top)
            {
                Series cached = cache.get(f.id);
                if (cached != null)
                {
                    f.risk = RiskScorer.score(cached.data, f);
                    if (f.risk != null)
                    {
                        riskById.put(f.id, f.risk);
                    }
                }
            }
            publishFlips(top, true);

            for (Flip f : top)
            {
                try
                {
                    f.risk = RiskScorer.score(series(f.id), f);
                    if (f.risk != null)
                    {
                        riskById.put(f.id, f.risk);
                    }
                }
                catch (IOException ex)
                {
                    log.debug("No history for {}", f.name, ex);
                }
            }
            publishFlips(top, false);
            publishOffers();
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
        catch (Exception e)
        {
            log.warn("Price refresh failed", e);
            SwingUtilities.invokeLater(() -> panel.setError("Price refresh failed: " + e.getMessage()));
        }
    }

    // ---------------------------------------------------------------- offers and profit

    private int slotCount()
    {
        return Math.max(1, Math.min(8, config.geSlots()));
    }

    private void publishProfit()
    {
        try
        {
            Set<String> exempt = exemptNames();
            ProfitSummary summary = tradeLog.summarize(sessionStart, name -> exempt.contains(name.toLowerCase()),
                System.currentTimeMillis());
            SwingUtilities.invokeLater(() -> panel.setProfit(summary));
        }
        catch (Exception e)
        {
            log.warn("Could not build profit summary", e);
        }
    }

    private void publishOffers()
    {
        try
        {
            List<OfferInfo> infos = buildOffers(false);
            int total = slotCount();
            int free = Math.max(0, total - tracker.activeCount());
            SwingUtilities.invokeLater(() -> panel.setOffers(infos, free, total));
        }
        catch (Exception e)
        {
            log.warn("Could not build offers", e);
        }
    }

    private void watch()
    {
        try
        {
            List<OfferInfo> infos = buildOffers(true);
            int total = slotCount();
            int free = Math.max(0, total - tracker.activeCount());
            SwingUtilities.invokeLater(() -> panel.setOffers(infos, free, total));
        }
        catch (Exception e)
        {
            log.warn("Offer check failed", e);
        }
    }

    private List<OfferInfo> buildOffers(boolean notify)
    {
        long now = System.currentTimeMillis();
        JsonObject latest = latestPrices;
        Set<String> exempt = exemptNames();
        Tracker.Offer[] offers = tracker.copy();
        List<OfferInfo> out = new ArrayList<>();
        int slots = slotCount();

        for (int i = 0; i < slots; i++)
        {
            Tracker.Offer o = offers[i];
            if (o == null)
            {
                out.add(OfferInfo.empty(i + 1));
                continue;
            }
            String status = String.format("%,d / %,d", o.sold, o.total);
            String advice = "";
            int level = 0;

            if (o.cancelled)
            {
                advice = "Cancelled. Collect your items or coins.";
                level = 3;
            }
            else if (o.done)
            {
                advice = o.buy ? "Bought. Collect your items." : "Sold. Collect your coins.";
                level = 2;
            }
            else
            {
                long idleMin = (now - Math.max(o.lastFillMs, o.startMs)) / 60_000;
                JsonObject p = latest == null ? null : latest.getAsJsonObject(String.valueOf(o.itemId));
                long low = num(p, "low");
                long high = num(p, "high");
                if (o.buy && low > 0 && o.price < low)
                {
                    long raise = low + 1;
                    boolean free = exempt.contains(o.name.toLowerCase());
                    if (high > 0 && high - tax(high, free) - raise <= 0)
                    {
                        advice = String.format("Outbid and the margin is gone at %,d. Consider cancelling.", raise);
                    }
                    else
                    {
                        advice = String.format("Outbid. The market bid is %,d, so raise to about %,d to fill.", low, raise);
                    }
                    level = 1;
                }
                else if (!o.buy && high > 0 && o.price > high)
                {
                    advice = String.format("Above market. Buyers are paying %,d, so lower to about %,d to sell faster.",
                        high, Math.max(1, high - 1));
                    level = 1;
                }
                else if (idleMin >= config.staleMinutes())
                {
                    advice = String.format("No fills for %d min. Still priced in line with the market, so wait or reprice.",
                        idleMin);
                    level = 1;
                }
                else
                {
                    advice = "On track.";
                }
            }

            out.add(new OfferInfo(i + 1, false, o.itemId, o.name, o.buy, o.price, o.total, o.sold, status, advice, level));
            if (notify && level == 1 && !o.notified && config.notifyOffers())
            {
                tracker.markNotified(i);
                notifier.notify(String.format("Flip Helper: slot %d (%s) needs attention", i + 1, o.name));
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- Grand Exchange overlay

    List<String[]> quote(int itemId)
    {
        JsonObject latest = latestPrices;
        JsonObject item = mappingById.get(itemId);
        if (latest == null || item == null)
        {
            return Collections.emptyList();
        }
        JsonObject p = latest.getAsJsonObject(String.valueOf(itemId));
        long low = num(p, "low");
        long high = num(p, "high");
        if (low <= 0 || high <= 0)
        {
            return Collections.emptyList();
        }
        long now = System.currentTimeMillis();
        boolean free = exemptNames().contains(item.get("name").getAsString().toLowerCase());
        long margin = high - tax(high, free) - low;
        List<String[]> lines = new ArrayList<>();
        lines.add(new String[]{"Buy at", String.format("%,d", low)});
        lines.add(new String[]{"Sell at", String.format("%,d", high)});
        lines.add(new String[]{"Margin", String.format("%s%,d (%.1f%%)", margin > 0 ? "+" : "", margin, 100.0 * margin / low)});
        Risk risk = riskById.get(itemId);
        if (risk != null)
        {
            lines.add(new String[]{"Risk", risk.score + " " + risk.level.name().toLowerCase()});
        }
        long limit = num(item, "limit");
        if (limit > 0)
        {
            lines.add(new String[]{"Limit left", String.format("%,d / %,d", limits.remaining(itemId, limit, now), limit)});
            long reset = limits.resetMs(itemId, now);
            if (reset > 0)
            {
                lines.add(new String[]{"Resets in", duration(reset)});
            }
        }
        return lines;
    }
}
