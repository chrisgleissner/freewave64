package uk.gleissner.webstarter;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class VoiceQuery {
    private static final Pattern MENU = Pattern.compile(
        "^(?:(?:show me|find|search for) (?:the )?)?menu (?:for|at|of) (.+)$",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern COMMAND = Pattern.compile(
        "^(?:please )?(?:open|go to|take me to|visit|search for|look up|find) +",
        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    static String key(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).toLowerCase(Locale.ROOT)
            .replaceAll("\\p{M}", "").replaceAll("[^\\p{L}\\p{N}]", "");
    }

    static String shortcut(String words, String[][] sites) {
        String spoken = key(COMMAND.matcher(words).replaceFirst(""));
        if (spoken.equals("lemonsixtyfour") || spoken.equals("lemonsixfour")) spoken = "lemon64";
        for (String[] site : sites) if (key(site[0]).equals(spoken)) return site[1];
        return null;
    }

    static String query(String words) {
        Matcher menu = MENU.matcher(words.trim());
        if (menu.matches()) return menu.group(1) + " restaurant menu";
        return COMMAND.matcher(words.trim()).replaceFirst("").trim();
    }

    static String spokenAddress(String text) {
        return text.replaceAll("(?iu)\\s+(dot|punkt|punto|point|kropka|ponto)\\s+", ".");
    }
}
