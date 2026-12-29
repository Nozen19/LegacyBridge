package dev.legacybridge.proto;

import java.util.ArrayList;
import java.util.List;

/** Splits long chat lines to the 119 character limit of 1.3 - 1.6 clients, keeping colours. */
public final class ChatSplit {
    public static final int LIMIT = 119;

    private ChatSplit() {
    }

    public static List<String> split(String text) {
        List<String> lines = new ArrayList<String>();
        if (text.length() <= LIMIT) {
            lines.add(text);
            return lines;
        }
        String prefix = "";
        String rest = text;
        while (!prefix.isEmpty() ? prefix.length() + rest.length() > LIMIT : rest.length() > LIMIT) {
            int limit = LIMIT - prefix.length();
            int cut = limit;
            int space = rest.lastIndexOf(' ', limit);
            if (space > limit / 2) {
                cut = space;
            }
            if (cut > 0 && rest.charAt(cut - 1) == '\u00a7') {
                cut--;
            }
            if (cut <= 0) {
                cut = limit;
            }
            String piece = rest.substring(0, cut);
            String line = prefix + piece;
            lines.add(line);
            prefix = lastColours(line);
            rest = rest.substring(cut);
            if (rest.startsWith(" ")) {
                rest = rest.substring(1);
            }
            if (prefix.length() >= 111) {
                prefix = "";
            }
        }
        if (!rest.isEmpty() || lines.isEmpty()) {
            lines.add(prefix + rest);
        }
        return lines;
    }

    static String lastColours(String text) {
        String colour = "";
        StringBuilder formatting = new StringBuilder();
        int i = 0;
        while (i + 1 < text.length()) {
            if (text.charAt(i) == '\u00a7') {
                char code = Character.toLowerCase(text.charAt(i + 1));
                i++;
                if (code >= '0' && code <= '9' || code >= 'a' && code <= 'f') {
                    colour = "\u00a7" + code;
                    formatting.setLength(0);
                } else if (code == 'r') {
                    colour = "";
                    formatting.setLength(0);
                } else if (code >= 'k' && code <= 'o') {
                    formatting.append('\u00a7').append(code);
                }
            }
            i++;
        }
        return colour + formatting;
    }
}
