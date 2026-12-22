package dev.chatguard.client;

import dev.chatguard.core.Category;
import dev.chatguard.core.Flag;
import dev.chatguard.core.Store;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class ChatGuardScreen extends Screen {
    private enum Tab { MESSAGES, FILTERS, WHITELIST, SETTINGS }

    private static final int ROW = 34;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final Store store;
    private Tab tab = Tab.MESSAGES;
    private String query = "";
    private Category category;
    private Flag.Status status;
    private int page;
    private EditBox input;

    public ChatGuardScreen(Store store) {
        super(Component.literal("ChatGuard"));
        this.store = store;
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private int left() { return Math.max(6, width / 2 - 210); }
    private int panel() { return width - left() * 2; }
    private int perPage() { return Math.max(1, (height - 110) / ROW); }

    private Button button(String label, int x, int y, int w, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(x, y, w, 20).build());
    }

    @Override
    protected void init() {
        int w = panel() / 4;
        for (Tab t : Tab.values()) {
            button((t == tab ? "\u25b6 " : "") + nice(t.name()), left() + t.ordinal() * w, 20, w - 2, () -> {
                tab = t;
                page = 0;
                rebuildWidgets();
            });
        }
        if (tab == Tab.MESSAGES) initMessages();
        else if (tab == Tab.SETTINGS) initSettings();
        else initList();
    }

    private void initMessages() {
        int half = panel() / 2;
        input = new EditBox(font, left(), 44, half - 4, 20, Component.literal("Search"));
        input.setHint(Component.literal("Search..."));
        input.setValue(query);
        input.setResponder(text -> {
            if (text.equals(query)) return;
            query = text;
            page = 0;
            rebuildWidgets();
            setFocused(input);
        });
        addRenderableWidget(input);
        button(category == null ? "All types" : nice(category.name()), left() + half, 44, half / 2 - 2, () -> {
            Category[] all = Category.values();
            int next = category == null ? 0 : category.ordinal() + 1;
            category = next == all.length ? null : all[next];
            page = 0;
            rebuildWidgets();
        });
        button(status == null ? "Any status" : nice(status.name()), left() + half + half / 2, 44, half / 2, () -> {
            Flag.Status[] all = Flag.Status.values();
            int next = status == null ? 0 : status.ordinal() + 1;
            status = next == all.length ? null : all[next];
            page = 0;
            rebuildWidgets();
        });
        List<Flag> shown = visible(store.search(query, category, status));
        for (int i = 0; i < shown.size(); i++) {
            Flag flag = shown.get(i);
            int y = 70 + i * ROW;
            button(flag.status == Flag.Status.REVIEWED ? "Unmark" : "Reviewed", left() + panel() - 122, y, 60,
                    () -> mark(flag, Flag.Status.REVIEWED));
            button(flag.status == Flag.Status.FALSE_POSITIVE ? "Unmark" : "False +", left() + panel() - 60, y, 60,
                    () -> mark(flag, Flag.Status.FALSE_POSITIVE));
            button("Clear", left() + panel() - 184, y, 58, () -> {
                store.remove(flag);
                rebuildWidgets();
            });
        }
        pager(store.search(query, category, status).size());
        button("Clear reviewed", left() + panel() / 2 - 55, height - 24, 110, () -> {
            store.clearReviewed();
            page = 0;
            rebuildWidgets();
        });
    }

    private void initList() {
        boolean filters = tab == Tab.FILTERS;
        input = new EditBox(font, left(), 44, panel() - 64, 20, Component.literal("Add"));
        input.setMaxLength(filters ? 80 : 16);
        input.setHint(Component.literal(filters ? "Word or phrase to flag" : "Trusted username"));
        addRenderableWidget(input);
        button("Add", left() + panel() - 60, 44, 60, () -> {
            String value = input.getValue().trim();
            if (value.isEmpty()) return;
            (filters ? store.filters : store.whitelist).add(value);
            store.save();
            rebuildWidgets();
        });
        List<String> items = entries();
        List<String> shown = visible(items);
        for (int i = 0; i < shown.size(); i++) {
            String item = shown.get(i);
            button("Remove", left() + panel() - 60, 70 + i * ROW, 60, () -> {
                (filters ? store.filters : store.whitelist).remove(item);
                store.save();
                rebuildWidgets();
            });
        }
        pager(items.size());
    }

    private void initSettings() {
        int w = panel() / 2;
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        labels.add("Scanning: " + onOff(store.enabled));
        actions.add(() -> store.enabled = !store.enabled);
        labels.add("Server messages: " + onOff(store.scanSystemMessages));
        actions.add(() -> store.scanSystemMessages = !store.scanSystemMessages);
        labels.add("Spam detection: " + onOff(store.spamDetection));
        actions.add(() -> store.spamDetection = !store.spamDetection);
        labels.add("Sound alerts: " + onOff(store.soundAlerts));
        actions.add(() -> store.soundAlerts = !store.soundAlerts);
        for (Category c : Category.values()) {
            labels.add(nice(c.name()) + ": " + onOff(!store.disabled.contains(c)));
            actions.add(() -> {
                if (!store.disabled.remove(c)) store.disabled.add(c);
            });
        }
        for (int i = 0; i < labels.size(); i++) {
            Runnable action = actions.get(i);
            button(labels.get(i), left() + (i % 2) * w, 46 + (i / 2) * 22, w - 2, () -> {
                action.run();
                store.save();
                rebuildWidgets();
            });
        }
    }

    private void pager(int total) {
        int pages = Math.max(1, (total + perPage() - 1) / perPage());
        button("< Prev", left(), height - 24, 60, () -> { page--; rebuildWidgets(); }).active = page > 0;
        button("Next >", left() + panel() - 60, height - 24, 60, () -> { page++; rebuildWidgets(); }).active = page < pages - 1;
    }

    private void mark(Flag flag, Flag.Status value) {
        flag.status = flag.status == value ? Flag.Status.NEW : value;
        store.save();
        rebuildWidgets();
    }

    private List<String> entries() {
        return new ArrayList<>(tab == Tab.FILTERS ? store.filters : store.whitelist);
    }

    private <T> List<T> visible(List<T> all) {
        int pages = Math.max(1, (all.size() + perPage() - 1) / perPage());
        page = Math.max(0, Math.min(page, pages - 1));
        int from = page * perPage();
        return all.subList(from, Math.min(all.size(), from + perPage()));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xA8000000);
        graphics.fill(left() - 8, 2, left() + panel() + 8, height - 2, 0xF0121822);
        graphics.fill(left() - 8, 2, left() + panel() + 8, 4, 0xFF55D6BE);
        graphics.fill(left(), 14, left() + panel(), 15, 0xFF263746);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        graphics.text(font, "CHATGUARD  /  MODERATION CENTER", left(), 7, 0xFF75E6D0);
        if (!store.error().isEmpty()) graphics.text(font, store.error(), left() + 70, 8, 0xFFFF5555);
        if (tab == Tab.MESSAGES) {
            List<Flag> shown = visible(store.search(query, category, status));
            if (shown.isEmpty()) graphics.text(font, "No flagged messages here.", left(), 76, 0xFFAAAAAA);
            int room = panel() - 190;
            for (int i = 0; i < shown.size(); i++) {
                Flag f = shown.get(i);
                int y = 70 + i * ROW;
                line(graphics, TIME.format(Instant.ofEpochMilli(f.time)) + "  " + f.sender, y, room, 0xFFFFD166);
                line(graphics, f.message, y + 10, room, 0xFFFFFFFF);
                line(graphics, nice(f.status.name()) + " | " + f.reason, y + 20, room, 0xFF9AA5B1);
            }
        } else if (tab != Tab.SETTINGS) {
            List<String> shown = visible(entries());
            for (int i = 0; i < shown.size(); i++) line(graphics, shown.get(i), 76 + i * ROW, panel() - 70, 0xFFFFFFFF);
        }
    }

    private void line(GuiGraphicsExtractor graphics, String text, int y, int room, int color) {
        graphics.text(font, font.plainSubstrByWidth(text, room), left(), y, color);
    }

    private static String onOff(boolean value) { return value ? "ON" : "OFF"; }

    private static String nice(String name) {
        return name.charAt(0) + name.substring(1).toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
    }
}
