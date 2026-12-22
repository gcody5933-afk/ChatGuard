package dev.chatguard.core;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Splits server-formatted chat such as "<Steve> hi" or "[VIP] Steve: hi". */
public record ChatLine(String sender, String body) {
    private static final Pattern FORMAT = Pattern.compile(
            "^(?:\\[[^\\]]{1,24}\\]\\s*)*(?:<(\\w{3,16})>|(\\w{3,16})\\s*[:\u00bb])\\s*(.+)$");

    public static ChatLine parse(String line) {
        String clean = line.replaceAll("\u00a7.", "");
        Matcher m = FORMAT.matcher(clean);
        if (!m.matches()) return new ChatLine("Server/unknown", clean);
        return new ChatLine(m.group(1) != null ? m.group(1) : m.group(2), m.group(3));
    }
}
