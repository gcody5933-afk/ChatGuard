package dev.chatguard.core;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Whole-word and whole-phrase matching on normalized text. */
public final class Detector {
    public record Match(Category category, String reason) {}
    private record Rule(Category category, String term, Pattern pattern) {}

    private final List<Rule> builtIn = new ArrayList<>();

    public Detector() {
        // Slur lists are ROT13 encoded so the source does not display them.
        for (String s : "avttre,avttn,puvax,fcvp,xvxr,tbbx,jrgonpx,ornare,enturnq".split(",")) add(Category.RACISM, rot13(s), "s?");
        for (String s : "snttbg,snt,genaal,ergneq,ergneqrq".split(",")) add(Category.DISCRIMINATION, rot13(s), "s?");
        for (String s : ("i will kill you,ill kill you,im going to kill you,im gonna kill you,i will hurt you,ill hurt you,"
                + "i will find you,ill find you,i know where you live,i will dox you,ill dox you,i will swat you,ill swat you")
                .split(",")) add(Category.THREAT, s, "");
        for (String s : "kys,kill yourself,kill urself,go die,neck yourself,unalive yourself,drink bleach".split(",")) add(Category.HARASSMENT, s, "");
        for (String s : ("nobody likes you,no one likes you,you are worthless,youre worthless,ur worthless,you are useless,"
                + "youre useless,ur useless,you are trash,youre trash,ur trash,you suck,loser,everyone hates you").split(",")) add(Category.BULLYING, s, "s?");
        // Ordinary profanity is intentionally NOT flagged. Keep sexual-content terms here.
        for (String s : "porn,porno,blowjob,handjob,pussy,cunt,whore,slut".split(",")) add(Category.NSFW, s, "(?:s|es|ed|er|ing|in|ty)?");
        for (String s : "nudes,send nudes,dick pic,suck my dick,sex pics,horny".split(",")) add(Category.NSFW, s, "s?");
    }

    public List<Match> scan(String message, Collection<String> customFilters) {
        String text = normalize(message);
        List<Match> found = new ArrayList<>();
        for (Rule r : builtIn) {
            if (r.pattern.matcher(text).find()) found.add(new Match(r.category, "matched \"" + r.term + "\""));
        }
        for (String filter : customFilters) {
            String term = normalize(filter);
            if (!term.isEmpty() && compile(term, "").matcher(text).find()) {
                found.add(new Match(Category.CUSTOM, "matched custom filter \"" + filter + "\""));
            }
        }
        found.sort(Comparator.comparing(Match::category));
        return found;
    }

    private void add(Category category, String term, String suffix) {
        builtIn.add(new Rule(category, term, compile(normalize(term), suffix)));
    }

    /** Allows stretched letters ("shiiit") but never fewer letters than the term has. */
    private static Pattern compile(String term, String suffix) {
        StringBuilder regex = new StringBuilder("(?<![\\p{L}\\p{N}])");
        int i = 0;
        while (i < term.length()) {
            int c = term.codePointAt(i);
            int count = 0;
            while (i < term.length() && term.codePointAt(i) == c) {
                i += Character.charCount(c);
                count++;
            }
            String one = c == ' ' ? " " : Pattern.quote(Character.toString(c));
            regex.append("(?:").append(one).append("){").append(count).append(",}");
        }
        return Pattern.compile(regex.append(suffix).append("(?![\\p{L}\\p{N}])").toString());
    }

    public static String normalize(String input) {
        String s = input.replaceAll("\u00a7.", "");
        s = Normalizer.normalize(s, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
        s = s.replaceAll("['\u2019\u200b-\u200d\ufeff]", "");
        // Common Cyrillic and Greek look-alikes.
        String from = "\u0430\u0435\u043e\u0440\u0441\u0443\u0445\u0456\u043a\u03b1\u03bf\u03b9";
        String to = "aeopcyxikaoi";
        for (int i = 0; i < from.length(); i++) s = s.replace(from.charAt(i), to.charAt(i));

        List<String> words = new ArrayList<>();
        StringBuilder letters = new StringBuilder();
        for (String raw : s.split("\\s+")) {
            String word = raw.replaceAll("[!?.,:;]+$", "");
            if (word.codePoints().anyMatch(Character::isLetter)) word = deLeet(word);
            for (String part : word.split("[^\\p{L}\\p{N}]+")) {
                if (part.isEmpty()) continue;
                // Rejoin spelled-out words such as "k y s" or "k.y.s".
                if (part.length() == 1 && Character.isLetter(part.charAt(0))) {
                    letters.append(part);
                } else {
                    flush(words, letters);
                    words.add(part);
                }
            }
        }
        flush(words, letters);
        return String.join(" ", words);
    }

    private static void flush(List<String> words, StringBuilder letters) {
        if (letters.length() >= 3) words.add(letters.toString());
        else for (char c : letters.toString().toCharArray()) words.add(String.valueOf(c));
        letters.setLength(0);
    }

    private static String deLeet(String w) {
        return w.replace('0', 'o').replace('1', 'i').replace('!', 'i').replace('3', 'e').replace('4', 'a')
                .replace('5', 's').replace('7', 't').replace('@', 'a').replace('$', 's');
    }

    private static String rot13(String s) {
        StringBuilder out = new StringBuilder();
        for (char c : s.toCharArray()) out.append((char) ((c - 'a' + 13) % 26 + 'a'));
        return out.toString();
    }
}
