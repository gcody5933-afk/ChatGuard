package dev.chatguard;

import dev.chatguard.core.*;
import java.nio.file.Files;

public final class CoreTest {
    private static int passed, failed;

    private static void check(String name, boolean ok) {
        if (ok) passed++;
        else { failed++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) throws Exception {
        Detector d = new Detector();
        java.util.List<String> none = java.util.List.of();
        String[] bad = {"kys", "K Y S", "k.y.s", "kyyyys", "kill yourself!", "I'll kill you", "you are trash",
                "l0ser", "sh1t", "sh!t", "$hit", "fuuuuck", "f u c k", "fucking", "\u00a7cbitch", "send nud3s",
                "\u0455hit sh\u0456t", "r3t4rd", "n1gg3r"};
        String[] fine = {"hello everyone", "Scunthorpe", "nice class assignment", "Niger is a country", "spiced apples",
                "that skyscraper", "I will kill the dragon", "good game, you did great", "shiitake mushrooms",
                "cocktail", "meet at 455 100", "raccoon", "pass the hit", "Dickens novel", "analysis"};
        for (String s : bad) check("should flag: " + s, !d.scan(s, none).isEmpty());
        for (String s : fine) check("should not flag: " + s, d.scan(s, none).isEmpty());
        check("custom filter", d.scan("free DIAM0NDS here", java.util.List.of("diamonds")).size() == 1);
        check("priority", d.scan("ur trash, i will kill you", none).get(0).category() == Category.THREAT);

        check("angle format", ChatLine.parse("<Steve> hi").equals(new ChatLine("Steve", "hi")));
        check("rank format", ChatLine.parse("[VIP] Alex_1: kys").equals(new ChatLine("Alex_1", "kys")));
        check("system line", ChatLine.parse("Server restarting").sender().equals("Server/unknown"));

        var dir = Files.createTempDirectory("cg");
        Store a = new Store(dir);
        check("flag recorded", a.process("Bob", "kys\tnow \\t", 1000) != null);
        check("clean ignored", a.process("Bob", "hello", 2000) == null);
        Store spam = new Store(Files.createTempDirectory("cg-spam"));
        Flag spamFlag = null;
        for (int i = 0; i < 6; i++) spamFlag = spam.process("Flooder", "message " + i, 1000 + i * 500);
        check("rapid chat flood flagged", spamFlag != null && spamFlag.category == Category.SPAM);
        Store repeat = new Store(Files.createTempDirectory("cg-repeat"));
        repeat.process("Echo", "same text", 1000);
        repeat.process("Echo", "same text", 2000);
        check("repeated chat flagged", repeat.process("Echo", "same text", 3000) != null);
        check("duplicate suppressed", a.process("Bob", "kys\tnow \\t", 1200) != null
                && a.search("", null, null).size() == 1);
        a.whitelist.add("Friend");
        check("whitelist ignores case", a.process("friend", "kys", 3000) == null);
        a.filters.add("banana");
        a.disabled.add(Category.NSFW);
        a.scanSystemMessages = false;
        check("disabled category", a.process("Bob", "shit", 4000) == null);
        a.search("", null, null).get(0).status = Flag.Status.REVIEWED;
        a.save();

        Store b = new Store(dir);
        var all = b.search("", null, null);
        check("flag survives restart", all.size() == 1 && all.get(0).message.equals("kys\tnow \\t")
                && all.get(0).status == Flag.Status.REVIEWED && all.get(0).time == 1000);
        check("settings survive restart", b.filters.contains("banana") && b.whitelist.contains("FRIEND")
                && b.disabled.contains(Category.NSFW) && !b.scanSystemMessages && b.enabled);
        check("search", b.search("bob", Category.HARASSMENT, Flag.Status.REVIEWED).size() == 1
                && b.search("zzz", null, null).isEmpty() && b.search("", Category.THREAT, null).isEmpty());
        b.filters.remove("banana");
        b.save();
        check("filter removal saved", new Store(dir).filters.isEmpty());
        Store cleanup = new Store(dir);
        cleanup.disabled.remove(Category.NSFW);
        Flag reviewed = cleanup.search("", null, null).get(0);
        cleanup.remove(reviewed);
        check("individual clear", cleanup.search("", null, null).isEmpty());
        cleanup.process("Bob", "kys", 5000);
        cleanup.search("", null, null).get(0).status = Flag.Status.REVIEWED;
        cleanup.save();
        cleanup.process("Bob", "shit", 6000);
        cleanup.clearReviewed();
        check("clear reviewed preserves new flags", cleanup.search("", null, null).size() == 1
                && cleanup.search("", null, null).get(0).status == Flag.Status.NEW);

        System.out.println(passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }
}
