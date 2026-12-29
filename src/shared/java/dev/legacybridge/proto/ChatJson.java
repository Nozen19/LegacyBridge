package dev.legacybridge.proto;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Converts modern chat JSON into the section-sign strings that pre-1.7 clients understand. */
public final class ChatJson {
    private static final Map<String, Character> COLORS = new HashMap<String, Character>();
    private static final Map<String, String> LANG = new HashMap<String, String>();

    static {
        String[] names = {
            "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
            "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"
        };
        for (int i = 0; i < names.length; i++) {
            COLORS.put(names[i], Character.forDigit(i, 16));
        }
        LANG.put("chat.type.text", "<%s> %s");
        LANG.put("chat.type.emote", "* %s %s");
        LANG.put("chat.type.announcement", "[%s] %s");
        LANG.put("chat.type.admin", "[%s: %s]");
        LANG.put("chat.type.achievement", "%s has just earned the achievement %s");
        LANG.put("chat.type.achievement.taken", "%s has lost the achievement %s");
        LANG.put("multiplayer.player.joined", "%s joined the game");
        LANG.put("multiplayer.player.left", "%s left the game");
        LANG.put("commands.generic.permission", "You do not have permission to use this command");
        LANG.put("commands.generic.notFound", "Unknown command. Try /help for a list of commands");
        LANG.put("death.attack.generic", "%1$s died");
        LANG.put("death.attack.player", "%1$s was slain by %2$s");
        LANG.put("death.attack.mob", "%1$s was slain by %2$s");
        LANG.put("death.attack.arrow", "%1$s was shot by %2$s");
        LANG.put("death.attack.fall", "%1$s hit the ground too hard");
        LANG.put("death.attack.drown", "%1$s drowned");
        LANG.put("death.attack.lava", "%1$s tried to swim in lava");
        LANG.put("death.attack.inFire", "%1$s went up in flames");
        LANG.put("death.attack.onFire", "%1$s burned to death");
        LANG.put("death.attack.explosion", "%1$s blew up");
        LANG.put("death.attack.outOfWorld", "%1$s fell out of the world");
        LANG.put("death.attack.starve", "%1$s starved to death");
        LANG.put("death.attack.cactus", "%1$s was pricked to death");
        LANG.put("death.attack.magic", "%1$s was killed by magic");
        LANG.put("death.fell.accident.generic", "%1$s fell from a high place");
        LANG.put("gameMode.survival", "Survival Mode");
        LANG.put("gameMode.creative", "Creative Mode");
        LANG.put("gameMode.adventure", "Adventure Mode");
        LANG.put("disconnect.spam", "Kicked for spamming");
        LANG.put("disconnect.kicked", "Was kicked from the game");
        LANG.put("multiplayer.disconnect.kicked", "Kicked by an operator");
        LANG.put("multiplayer.disconnect.server_shutdown", "Server closed");
    }

    private ChatJson() {
    }

    public static String toLegacy(String json) {
        try {
            Object root = MiniJson.parse(json);
            Out out = new Out();
            walk(root, new Style(), out, 0);
            return out.sb.toString();
        } catch (RuntimeException ignored) {
            return json;
        }
    }

    public static String wrapAs16(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 16);
        sb.append("{\"text\":");
        appendEscaped(sb, text);
        sb.append('}');
        return sb.toString();
    }

    private static void appendEscaped(StringBuilder sb, String text) {
        sb.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    @SuppressWarnings("unchecked")
    private static void walk(Object node, Style style, Out out, int depth) {
        if (depth > 32 || node == null) {
            return;
        }
        if (node instanceof String || node instanceof Boolean) {
            out.text(String.valueOf(node), style);
            return;
        }
        if (node instanceof List) {
            List<Object> list = (List<Object>) node;
            for (int i = 0; i < list.size(); i++) {
                walk(list.get(i), style, out, depth + 1);
            }
            return;
        }
        if (!(node instanceof Map)) {
            out.text(String.valueOf(node), style);
            return;
        }
        Map<String, Object> object = (Map<String, Object>) node;
        Style next = style.copy();
        if (object.containsKey("color")) {
            String color = asString(object.get("color"));
            if ("reset".equals(color)) {
                next.color = null;
                next.obf = false;
                next.strike = false;
                next.underlined = false;
                next.italic = false;
                next.bold = false;
            } else {
                next.color = COLORS.get(color);
            }
        }
        next.bold = flag(object, "bold", next.bold);
        next.italic = flag(object, "italic", next.italic);
        next.underlined = flag(object, "underlined", next.underlined);
        next.strike = flag(object, "strikethrough", next.strike);
        next.obf = flag(object, "obfuscated", next.obf);

        if (object.containsKey("text")) {
            out.text(asString(object.get("text")), next);
        } else if (object.containsKey("translate")) {
            String key = asString(object.get("translate"));
            String[] args;
            Object with = object.get("with");
            if (with instanceof List) {
                List<Object> list = (List<Object>) with;
                args = new String[list.size()];
                for (int i = 0; i < args.length; i++) {
                    Out argOut = new Out();
                    walk(list.get(i), new Style(), argOut, depth + 1);
                    args[i] = argOut.sb.toString();
                }
            } else {
                args = new String[0];
            }
            out.text(format(key, args), next);
        } else if (object.get("score") instanceof Map) {
            Map<String, Object> score = (Map<String, Object>) object.get("score");
            if (score.containsKey("value")) {
                out.text(asString(score.get("value")), next);
            }
        }
        Object extra = object.get("extra");
        if (extra instanceof List) {
            List<Object> list = (List<Object>) extra;
            for (int i = 0; i < list.size(); i++) {
                walk(list.get(i), next, out, depth + 1);
            }
        }
    }

    private static String asString(Object value) {
        return value == null ? "null" : String.valueOf(value);
    }

    private static boolean flag(Map<String, Object> object, String name, boolean fallback) {
        if (!object.containsKey(name)) {
            return fallback;
        }
        Object value = object.get(name);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }

    static String format(String key, String[] args) {
        String template = LANG.get(key);
        if (template == null) {
            if (args.length == 0) {
                return key;
            }
            StringBuilder sb = new StringBuilder(key);
            for (int i = 0; i < args.length; i++) {
                sb.append(' ').append(args[i]);
            }
            return sb.toString();
        }
        StringBuilder sb = new StringBuilder();
        int nextArg = 0;
        for (int i = 0; i < template.length(); i++) {
            char c = template.charAt(i);
            if (c != '%') {
                sb.append(c);
                continue;
            }
            if (i + 1 < template.length() && template.charAt(i + 1) == '%') {
                sb.append('%');
                i++;
                continue;
            }
            int explicit = -1;
            int j = i + 1;
            while (j < template.length() && Character.isDigit(template.charAt(j))) {
                j++;
            }
            if (j < template.length() && template.charAt(j) == '$' && j > i + 1) {
                explicit = Integer.parseInt(template.substring(i + 1, j)) - 1;
                j++;
            } else {
                j = i + 1;
            }
            if (j < template.length() && template.charAt(j) == 's') {
                int index = explicit >= 0 ? explicit : nextArg++;
                sb.append(index < args.length ? args[index] : "");
                i = j;
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static final class Out {
        final StringBuilder sb = new StringBuilder();
        Style current = new Style();

        void text(String text, Style style) {
            if (text.isEmpty()) {
                return;
            }
            if (!style.same(current)) {
                if (!current.plain()) {
                    sb.append("\u00a7r");
                }
                if (style.color != null) {
                    sb.append('\u00a7').append(style.color.charValue());
                }
                if (style.bold) {
                    sb.append("\u00a7l");
                }
                if (style.strike) {
                    sb.append("\u00a7m");
                }
                if (style.underlined) {
                    sb.append("\u00a7n");
                }
                if (style.italic) {
                    sb.append("\u00a7o");
                }
                if (style.obf) {
                    sb.append("\u00a7k");
                }
                current = style.copy();
            }
            sb.append(text);
        }
    }

    private static final class Style {
        Character color;
        boolean bold;
        boolean italic;
        boolean underlined;
        boolean strike;
        boolean obf;

        Style copy() {
            Style copy = new Style();
            copy.color = color;
            copy.bold = bold;
            copy.italic = italic;
            copy.underlined = underlined;
            copy.strike = strike;
            copy.obf = obf;
            return copy;
        }

        boolean plain() {
            return color == null && !bold && !italic && !underlined && !strike && !obf;
        }

        boolean same(Style other) {
            return Objects.equals(color, other.color)
                    && bold == other.bold
                    && italic == other.italic
                    && underlined == other.underlined
                    && strike == other.strike
                    && obf == other.obf;
        }
    }
}
