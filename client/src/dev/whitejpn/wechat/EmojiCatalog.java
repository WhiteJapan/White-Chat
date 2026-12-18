package dev.whitejpn.wechat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

final class EmojiCatalog {
    static final char FIRST_GLYPH = '\ue000';
    private static final int LAST_GLYPH = 0xefff;
    private static final int EMOJI_PRESENTATION = 0xfe0f;
    private static final int TEXT_PRESENTATION = 0xfe0e;
    private static final int JOINER = 0x200d;

    private final Node root = new Node();
    private final List<String> names = new ArrayList<>();
    private final Map<String, Integer> indexes = new HashMap<>();

    static EmojiCatalog load() {
        try (InputStream stream = EmojiCatalog.class.getResourceAsStream("/META-INF/whitechat-emoji-index.txt")) {
            if (stream == null) {
                throw new IOException("Missing WhiteChat emoji index");
            }
            EmojiCatalog catalog = new EmojiCatalog();
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.US_ASCII));
            String name;
            while ((name = reader.readLine()) != null) {
                catalog.add(name);
            }
            return catalog;
        } catch (IOException | IllegalArgumentException failure) {
            Logger.getLogger("WhiteChat").warning("Could not load emoji index: " + failure.getMessage());
            return new EmojiCatalog();
        }
    }

    private void add(String name) {
        int index = names.size();
        if (FIRST_GLYPH + index > LAST_GLYPH) {
            throw new IllegalArgumentException("Emoji catalog exceeds available private-use characters");
        }
        Node node = root;
        for (String hex : name.split("-")) {
            int code = Integer.parseInt(hex, 16);
            if (code != EMOJI_PRESENTATION) {
                node = node.children.computeIfAbsent(code, key -> new Node());
            }
        }
        if (node.glyph >= 0) {
            throw new IllegalArgumentException("Duplicate emoji sequence: " + name);
        }
        node.glyph = index;
        names.add(name);
        indexes.put(name, index);
    }

    Match match(String text, int start) {
        if (start > 0 && text.charAt(start - 1) == JOINER) {
            return null;
        }
        Node node = root;
        int glyph = -1;
        int end = start;
        for (int index = start; index < text.length();) {
            int code = text.codePointAt(index);
            if (code == TEXT_PRESENTATION) {
                return null;
            }
            if (code != EMOJI_PRESENTATION || index == start) {
                node = node.children.get(code);
                if (node == null) {
                    break;
                }
            }
            index += Character.charCount(code);
            if (node.glyph >= 0) {
                glyph = node.glyph;
                end = index;
            }
        }
        if (glyph < 0 || (end < text.length() && isContinuation(text.codePointAt(end)))) {
            return null;
        }
        return new Match(glyph, end);
    }

    private static boolean isContinuation(int code) {
        return code == JOINER || code == TEXT_PRESENTATION || code == 0x20e3
                || (code >= 0x1f3fb && code <= 0x1f3ff) || (code >= 0xe0020 && code <= 0xe007f);
    }

    boolean contains(char character) {
        return character >= FIRST_GLYPH && character - FIRST_GLYPH < names.size();
    }

    String name(int glyph) {
        return names.get(glyph);
    }

    int index(String name) {
        return indexes.getOrDefault(name, -1);
    }

    static final class Match {
        final int glyph;
        final int end;

        Match(int glyph, int end) {
            this.glyph = glyph;
            this.end = end;
        }
    }

    private static final class Node {
        final Map<Integer, Node> children = new HashMap<>();
        int glyph = -1;
    }
}
