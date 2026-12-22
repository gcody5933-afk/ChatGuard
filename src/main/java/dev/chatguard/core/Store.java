package dev.chatguard.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** All saved data, in plain UTF-8 files inside one folder. */
public final class Store {
    private static final int MAX_FLAGS = 2000;

    private final Path dir;
    private final Detector detector = new Detector();
    private final List<Flag> flags = new ArrayList<>();
    public final Set<String> filters = new TreeSet<>();
    public final Set<String> whitelist = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    public final EnumSet<Category> disabled = EnumSet.noneOf(Category.class);
    public boolean enabled = true;
    public boolean scanSystemMessages = true;
    private String error = "";
    public boolean spamDetection = true;
    public boolean soundAlerts = true;
    private final Map<String, java.util.ArrayDeque<Long>> recentTimes = new HashMap<>();
    private final Map<String, String> lastText = new HashMap<>();
    private final Map<String, Integer> repeats = new HashMap<>();

    public Store(Path dir) {
        this.dir = dir;
        load();
    }

    public String error() { return error; }

    /** Records a flag if the message matches. Returns null when nothing is flagged. */
    public Flag process(String sender, String message, long time) {
        if (!enabled || whitelist.contains(sender)) return null;
        List<Detector.Match> matches = new ArrayList<>(detector.scan(message, filters).stream()
                .filter(m -> !disabled.contains(m.category())).toList());
        if (spamDetection && !disabled.contains(Category.SPAM)) {
            String key = sender.toLowerCase(Locale.ROOT);
            java.util.ArrayDeque<Long> times = recentTimes.computeIfAbsent(key, k -> new java.util.ArrayDeque<>());
            times.addLast(time);
            while (!times.isEmpty() && time - times.peekFirst() > 5_000L) times.removeFirst();
            String normalized = Detector.normalize(message);
            if (normalized.equals(lastText.get(key))) repeats.merge(key, 1, Integer::sum);
            else { lastText.put(key, normalized); repeats.put(key, 1); }
            if (times.size() >= 6) matches.add(new Detector.Match(Category.SPAM, "message flood (6 messages in 5 seconds)"));
            else if (repeats.getOrDefault(key, 0) >= 3) matches.add(new Detector.Match(Category.SPAM, "repeated message"));
            else if (message.length() >= 12 && message.replaceAll("[^!?.,]", "").length() >= 10)
                matches.add(new Detector.Match(Category.SPAM, "excessive repeated punctuation"));
        }
        if (matches.isEmpty()) return null;
        String reason = String.join("; ", matches.stream().map(m -> m.category() + " " + m.reason()).toList());
        // Chat can arrive through overlapping Fabric callbacks on some clients.
        // Suppress an identical sender/message pair received within five seconds.
        for (int i = flags.size() - 1; i >= 0; i--) {
            Flag existing = flags.get(i);
            if (time - existing.time > 5_000L) break;
            if (existing.sender.equalsIgnoreCase(sender) && existing.message.equals(message)) return existing;
        }
        Flag flag = new Flag(time, sender, message, matches.get(0).category(), reason, Flag.Status.NEW);
        flags.add(flag);
        if (flags.size() > MAX_FLAGS) flags.remove(0);
        save();
        return flag;
    }


    /** Removes one flag from the saved moderation history. */
    public void remove(Flag flag) {
        if (flags.remove(flag)) save();
    }

    /** Removes all reviewed entries, leaving new and false-positive entries untouched. */
    public void clearReviewed() {
        if (flags.removeIf(flag -> flag.status == Flag.Status.REVIEWED)) save();
    }

    /** Newest first. A null category or status means "any". */
    public List<Flag> search(String query, Category category, Flag.Status status) {
        String q = query.toLowerCase(Locale.ROOT);
        List<Flag> out = new ArrayList<>();
        for (int i = flags.size() - 1; i >= 0; i--) {
            Flag f = flags.get(i);
            if (category != null && f.category != category) continue;
            if (status != null && f.status != status) continue;
            if (!(f.sender + "\n" + f.message + "\n" + f.reason).toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(f);
        }
        return out;
    }

    public void save() {
        try {
            Files.createDirectories(dir);
            List<String> rows = new ArrayList<>();
            for (Flag f : flags) {
                rows.add(String.join("\t", Long.toString(f.time), escape(f.sender), escape(f.message),
                        f.category.name(), escape(f.reason), f.status.name()));
            }
            write("flags.tsv", rows);
            write("filters.txt", new ArrayList<>(filters));
            write("whitelist.txt", new ArrayList<>(whitelist));
            List<String> settings = new ArrayList<>(List.of("enabled=" + enabled, "system=" + scanSystemMessages,
                    "spam=" + spamDetection, "sound=" + soundAlerts));
            for (Category c : disabled) settings.add("off=" + c.name());
            write("settings.txt", settings);
            error = "";
        } catch (IOException e) {
            error = "Could not save: " + e.getMessage();
        }
    }

    private void load() {
        try {
            filters.addAll(read("filters.txt"));
            whitelist.addAll(read("whitelist.txt"));
            for (String line : read("settings.txt")) {
                if (line.startsWith("enabled=")) enabled = Boolean.parseBoolean(line.substring(8));
                if (line.startsWith("system=")) scanSystemMessages = Boolean.parseBoolean(line.substring(7));
                if (line.startsWith("spam=")) spamDetection = Boolean.parseBoolean(line.substring(5));
                if (line.startsWith("sound=")) soundAlerts = Boolean.parseBoolean(line.substring(6));
                if (line.startsWith("off=")) {
                    for (Category c : Category.values()) if (c.name().equals(line.substring(4))) disabled.add(c);
                }
            }
            for (String line : read("flags.tsv")) {
                String[] p = line.split("\t", -1);
                if (p.length != 6) continue;
                try {
                    flags.add(new Flag(Long.parseLong(p[0]), unescape(p[1]), unescape(p[2]),
                            Category.valueOf(p[3]), unescape(p[4]), Flag.Status.valueOf(p[5])));
                } catch (IllegalArgumentException damagedLine) {
                    error = "Skipped a damaged saved entry";
                }
            }
        } catch (IOException e) {
            error = "Could not load: " + e.getMessage();
        }
    }

    private List<String> read(String name) throws IOException {
        Path file = dir.resolve(name);
        return Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : List.of();
    }

    private void write(String name, List<String> lines) throws IOException {
        Path temp = dir.resolve(name + ".tmp");
        Files.write(temp, lines, StandardCharsets.UTF_8);
        Files.move(temp, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r");
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                c = n == 't' ? '\t' : n == 'n' ? '\n' : n == 'r' ? '\r' : n;
            }
            out.append(c);
        }
        return out.toString();
    }
}
