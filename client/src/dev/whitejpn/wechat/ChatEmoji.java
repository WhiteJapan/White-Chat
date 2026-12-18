package dev.whitejpn.wechat;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ChatEmoji {
    private static final int ICON_SIZE = 8;
    private static final int ICON_PADDING = 1;
    public static final int ADVANCE = ICON_SIZE + ICON_PADDING * 2;
    private static final ThreadLocal<Boolean> DRAWING_RECEIVED_CHAT = new ThreadLocal<>();
    private static final char FIRST_GLYPH = EmojiCatalog.FIRST_GLYPH;
    private static final EmojiCatalog CATALOG = EmojiCatalog.load();
    private static final Logger LOGGER = Logger.getLogger("WhiteChat");
    private static final int[] SHORTCODE_POINTS = {
        0x1f44d, 0x1f44e, 0x1f602, 0x1f923, 0x1f600, 0x1f603, 0x1f604, 0x1f605,
        0x1f606, 0x1f609, 0x1f60a, 0x1f60d, 0x1f914, 0x1f62d, 0x1f622, 0x1f621,
        0x1f631, 0x1f4a9, 0x1f525, 0x1f389, 0x1f440, 0x1f480, 0x1f64f, 0x1f44f,
        0x1f60e, 0x1f62e, 0x1f633, 0x1f973, 0x2764, 0x2728, 0x1f4af, 0x1f680
    };

    // DiscordSRV's name mode emits emoji-java aliases; common Discord aliases also work.
    private static final String[] ALIASES = {
        "thumbsup|+1", "thumbsdown|-1", "joy", "rofl|rolling_on_the_floor_laughing",
        "grinning", "smiley", "smile", "sweat_smile", "laughing|satisfied", "wink", "blush", "heart_eyes",
        "thinking|thinking_face", "sob", "cry", "rage|pout", "scream", "poop|shit|hankey", "fire", "tada",
        "eyes", "skull", "pray", "clap", "sunglasses", "open_mouth", "flushed", "partying_face", "heart",
        "sparkles", "100", "rocket"
    };
    private static final Map<String, Integer> GLYPH_BY_ALIAS = new HashMap<>();
    private static final Map<Integer, String> ALIAS_BY_GLYPH = new HashMap<>();

    static {
        for (int index = 0; index < ALIASES.length; index++) {
            int glyph = CATALOG.index(Integer.toHexString(SHORTCODE_POINTS[index]));
            if (glyph >= 0) {
                String[] aliases = ALIASES[index].split("\\|");
                ALIAS_BY_GLYPH.put(glyph, aliases[0]);
                for (String alias : aliases) {
                    GLYPH_BY_ALIAS.put(alias, glyph);
                }
            }
        }
        loadDiscordAliases();
    }

    private static RenderAccess access;
    private static boolean renderFailed;

    private ChatEmoji() {
    }

    public static void drawReceivedChat(Runnable draw) {
        if (isDrawingReceivedChat()) {
            draw.run();
            return;
        }
        DRAWING_RECEIVED_CHAT.set(true);
        try {
            draw.run();
        } finally {
            DRAWING_RECEIVED_CHAT.remove();
        }
    }

    public static boolean isDrawingReceivedChat() {
        return Boolean.TRUE.equals(DRAWING_RECEIVED_CHAT.get());
    }

    public static String glyphs(String text) {
        return glyphs(text, false);
    }

    public static String glyphs(String text, boolean discordAliases) {
        StringBuilder result = null;
        for (int index = 0; index < text.length();) {
            int code = text.codePointAt(index);
            int end = index + Character.charCount(code);
            EmojiCatalog.Match match = CATALOG.match(text, index);
            int glyph = match == null ? -1 : match.glyph;
            if (match != null) {
                end = match.end;
            }
            if (discordAliases && code == ':' && (index == 0 || isAliasBoundary(text.charAt(index - 1))
                    || text.charAt(index - 1) == ':')) {
                int close = text.indexOf(':', end);
                if (close >= end && close - end <= 40
                        && (close + 1 == text.length() || isAliasBoundary(text.charAt(close + 1))
                        || text.charAt(close + 1) == ':')) {
                    Integer alias = GLYPH_BY_ALIAS.get(text.substring(end, close));
                    if (alias != null) {
                        glyph = alias;
                        end = close + 1;
                    }
                }
            }
            if (glyph >= 0) {
                if (result == null) {
                    result = new StringBuilder(text.length()).append(text, 0, index);
                }
                result.append((char) (FIRST_GLYPH + glyph));
            } else if (result != null) {
                result.append(text, index, end);
            }
            index = end;
        }
        return result == null ? text : result.toString();
    }

    private static boolean isAliasBoundary(char character) {
        return !Character.isLetterOrDigit(character) && character != '_' && character != '/' && character != '<';
    }

    private static void loadDiscordAliases() {
        String path = "/META-INF/whitechat-discord-emoji-aliases.txt";
        try (InputStream stream = ChatEmoji.class.getResourceAsStream(path)) {
            if (stream == null) {
                return;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.US_ASCII));
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                int separator = line.indexOf('\t');
                String alias = line.substring(0, separator);
                StringBuilder unicode = new StringBuilder();
                for (String code : line.substring(separator + 1).split("-")) {
                    unicode.appendCodePoint(Integer.parseInt(code, 16));
                }
                EmojiCatalog.Match match = CATALOG.match(unicode.toString(), 0);
                if (match != null && match.end == unicode.length()) {
                    GLYPH_BY_ALIAS.putIfAbsent(alias, match.glyph);
                    ALIAS_BY_GLYPH.putIfAbsent(match.glyph, alias);
                }
            }
        } catch (IOException | IllegalArgumentException failure) {
            LOGGER.log(Level.WARNING, "Could not read Discord emoji shortcodes", failure);
        }
    }

    public static String trimInput(String text, UnaryOperator<String> trim) {
        String mapped = glyphs(text);
        if (mapped == text) {
            return null;
        }
        int visible = trim.apply(mapped).length();
        if (visible == 0) {
            return "";
        }
        if (visible >= mapped.length()) {
            return text;
        }
        int end = 0;
        int units = 0;
        while (end < text.length()) {
            EmojiCatalog.Match match = CATALOG.match(text, end);
            int length = Character.charCount(text.codePointAt(end));
            if (units + (match == null ? length : 1) > visible) {
                break;
            }
            units += match == null ? length : 1;
            end = match == null ? end + length : match.end;
        }
        return text.substring(0, end);
    }

    public static boolean isGlyph(char character) {
        return CATALOG.contains(character);
    }

    static List<String> suggestions(String prefix) {
        List<String> matches = new ArrayList<>();
        for (String name : GLYPH_BY_ALIAS.keySet()) {
            if (name.startsWith(prefix.substring(1))) matches.add(":" + name + ":");
        }
        matches.sort(String::compareTo);
        return matches;
    }

    static String standardEmoji(String shortcode) {
        int glyph = GLYPH_BY_ALIAS.get(shortcode.substring(1, shortcode.length() - 1));
        StringBuilder unicode = new StringBuilder();
        for (String hex : CATALOG.name(glyph).split("-")) {
            unicode.appendCodePoint(Integer.parseInt(hex, 16));
        }
        return unicode.toString();
    }

    static String assetName(char character) {
        return CATALOG.name(character - FIRST_GLYPH);
    }

    @FunctionalInterface
    public interface TextDraw {
        int draw(String text, int x, int y, int color);
    }

    public static int drawLine(Object font, String text, int x, int y, int tint, TextDraw original) {
        return drawLine(font, text, x, y, tint, false, original);
    }

    public static int drawLine(Object font, String text, int x, int y, int tint, boolean shortcodes, TextDraw original) {
        String glyphText = glyphs(text, shortcodes);
        int first = nextGlyph(glyphText, 0);
        if (first < 0) {
            return original.draw(text, x, y, tint);
        }

        try {
            if (access == null && !renderFailed) {
                access = new RenderAccess(font.getClass());
            }
            if (!renderFailed) {
                return drawLineWithEmoji(font, glyphText, x, y, tint, original, first);
            }
        } catch (Exception | LinkageError failure) {
            renderFailed = true;
            LOGGER.log(Level.WARNING, "Could not draw chat emoji", failure);
        }
        return original.draw(fallbackNames(glyphText), x, y, tint);
    }

    static String fallbackNames(String text) {
        StringBuilder label = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            if (isGlyph(character)) {
                int glyph = character - FIRST_GLYPH;
                label.append(':').append(ALIAS_BY_GLYPH.getOrDefault(glyph, "emoji_" + CATALOG.name(glyph))).append(':');
            } else {
                label.append(character);
            }
        }
        return label.toString();
    }

    static float drawAlpha(int color) {
        // FontRenderer treats a missing alpha channel as fully opaque.
        return (color & 0xfc000000) == 0 ? 1f : (color >>> 24) / 255f;
    }

    private static int drawLineWithEmoji(Object font, String text, int x, int y, int tint, TextDraw original,
                                         int first) throws Exception {
        float alpha = drawAlpha(tint);
        int start = 0;
        String style = "";
        List<PlacedGlyph> icons = new ArrayList<>();
        for (int index = first; index >= 0; index = nextGlyph(text, start)) {
            if (index > start) {
                String segment = style + text.substring(start, index);
                original.draw(segment, x, y, tint);
                x += (Integer) ChatBridge.call(access.width, font, segment);
                style = (String) ChatBridge.call(access.format, null, segment);
            }
            char character = text.charAt(index);
            icons.add(new PlacedGlyph(character - FIRST_GLYPH, x + ICON_PADDING));
            x += ADVANCE + (style.indexOf("\u00a7l") >= 0 ? 1 : 0);
            start = index + 1;
        }
        int right = start == text.length() ? x : original.draw(style + text.substring(start), x, y, tint);
        for (PlacedGlyph icon : icons) {
            access.drawGlyph(icon.index, icon.x, y, alpha);
        }
        return right;
    }

    private static final class PlacedGlyph {
        private final int index;
        private final int x;

        PlacedGlyph(int index, int x) {
            this.index = index;
            this.x = x;
        }
    }

    private static int nextGlyph(String text, int start) {
        for (int index = start; index < text.length(); index++) {
            if (isGlyph(text.charAt(index))) {
                return index;
            }
        }
        return -1;
    }

    private static final class RenderAccess {
        private final Method rectangle;
        private final Method width;
        private final Method format;
        private final Map<Integer, PixelRun[]> artwork = new HashMap<>();
        private EmojiTextures textures;

        RenderAccess(Class<?> font) throws Exception {
            Class<?> gui = Class.forName("net.minecraft.client.gui.Gui", false, font.getClassLoader());
            rectangle = ChatBridge.method(gui, "func_73734_a", int.class, int.class, int.class, int.class, int.class);
            width = ChatBridge.method(font, "func_78256_a", String.class);
            format = ChatBridge.method(font, "func_78282_e", String.class);
            try {
                textures = new EmojiTextures(font.getClassLoader());
            } catch (ReflectiveOperationException | LinkageError failure) {
                LOGGER.log(Level.FINE, "HD emoji renderer unavailable", failure);
            }
        }

        private static BufferedImage loadArtwork(int glyph, WindowsEmoji windows) throws IOException {
            String name = CATALOG.name(glyph);
            if (windows != null) {
                try {
                    BufferedImage image = windows.artwork(name);
                    if (image != null) return image;
                } catch (RuntimeException | LinkageError failure) {
                    LOGGER.log(Level.FINE, "Could not render Windows emoji " + name, failure);
                }
            }
            String path = "/assets/whitechat/textures/emoji/" + name + ".png";
            try (InputStream stream = ChatEmoji.class.getResourceAsStream(path)) {
                if (stream == null) {
                    throw new IOException("Missing WhiteChat emoji artwork: " + path);
                }
                BufferedImage original = ImageIO.read(stream);
                if (original == null) {
                    throw new IOException("Invalid WhiteChat emoji artwork: " + path);
                }
                return original;
            }
        }

        private static BufferedImage resizeArtwork(BufferedImage source) {
            // Halving first preserves features a direct downscale can skip.
            while (source.getWidth() >= ICON_SIZE * 2 && source.getHeight() >= ICON_SIZE * 2) {
                source = resize(source, source.getWidth() / 2, source.getHeight() / 2,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            }
            return resize(source, ICON_SIZE, ICON_SIZE, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        }

        private static BufferedImage resize(BufferedImage source, int width, int height, Object interpolation) {
            BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D graphics = result.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
                graphics.drawImage(source, 0, 0, width, height, null);
            } finally {
                graphics.dispose();
            }
            return result;
        }

        private static PixelRun[] pixelRuns(BufferedImage icon) {
            List<PixelRun> runs = new ArrayList<>();
            for (int y = 0; y < ICON_SIZE; y++) {
                for (int start = 0; start < ICON_SIZE;) {
                    int color = icon.getRGB(start, y);
                    int end = start + 1;
                    while (end < ICON_SIZE && color == icon.getRGB(end, y)) {
                        end++;
                    }
                    if ((color >>> 24) >= 32) {
                        runs.add(new PixelRun(start, end, y, color));
                    }
                    start = end;
                }
            }
            return runs.toArray(new PixelRun[0]);
        }

        void drawGlyph(int glyph, int x, int y, float alpha) throws IOException {
            WindowsEmoji windows = System.getenv("WINDIR") != null && WhiteChatSettings.windowsEmoji()
                    ? WindowsEmoji.installed() : null;
            int cacheKey = windows == null ? glyph : glyph + 0x10000;
            if (textures != null) {
                try {
                    BufferedImage original = textures.contains(cacheKey) ? null
                            : loadArtwork(glyph, windows);
                    textures.draw(cacheKey, original, x, y, ICON_SIZE, alpha);
                    return;
                } catch (RuntimeException | LinkageError failure) {
                    LOGGER.log(Level.WARNING, "HD emoji drawing failed, using the compatibility renderer", failure);
                    textures = null;
                }
            }
            PixelRun[] runs = artwork.get(cacheKey);
            if (runs == null) {
                runs = pixelRuns(resizeArtwork(loadArtwork(glyph, windows)));
                artwork.put(cacheKey, runs);
            }
            for (PixelRun run : runs) {
                int opacity = Math.round((run.color >>> 24) * alpha);
                if (opacity > 0) {
                    ChatBridge.call(rectangle, null, x + run.start, y + run.y, x + run.end, y + run.y + 1,
                            (run.color & 0xffffff) | (opacity << 24));
                }
            }
        }
    }

    private static final class PixelRun {
        private final int start;
        private final int end;
        private final int y;
        private final int color;

        PixelRun(int start, int end, int y, int color) {
            this.start = start;
            this.end = end;
            this.y = y;
            this.color = color;
        }
    }
}
