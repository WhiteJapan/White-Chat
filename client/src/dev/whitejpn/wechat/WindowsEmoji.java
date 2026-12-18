package dev.whitejpn.wechat;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

final class WindowsEmoji {
    private static final class Installed {
        static final WindowsEmoji FONT = load();
    }

    static WindowsEmoji installed() {
        return Installed.FONT;
    }

    private static final int SIZE = 72;
    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);
    private final Font font;
    private final ByteBuffer colors, palettes;
    private final int baseOffset, layerOffset, paletteOffset, paletteLength;
    private final int[] baseGlyphs;

    private WindowsEmoji(Path path) throws Exception {
        try (InputStream stream = Files.newInputStream(path)) {
            font = Font.createFont(Font.TRUETYPE_FONT, stream).deriveFont(72f);
        }
        ByteBuffer file = ByteBuffer.wrap(Files.readAllBytes(path));
        colors = table(file, 0x434f4c52); // COLR
        palettes = table(file, 0x4350414c); // CPAL
        // The version 1 table can also carry version 0 layer records.
        baseGlyphs = new int[unsigned(colors, 2)];
        baseOffset = colors.getInt(4);
        layerOffset = colors.getInt(8);
        paletteLength = unsigned(palettes, 2);
        paletteOffset = palettes.getInt(8) + 4 * unsigned(palettes, 12);
        for (int i = 0; i < baseGlyphs.length; i++) {
            baseGlyphs[i] = unsigned(colors, baseOffset + 6 * i);
        }
    }

    private static WindowsEmoji load() {
        String windows = System.getenv("WINDIR");
        if (windows == null) return null;
        try {
            return new WindowsEmoji(Paths.get(windows, "Fonts", "seguiemj.ttf"));
        } catch (Exception | LinkageError unavailable) {
            return null;
        }
    }

    BufferedImage artwork(String codepoints) {
        StringBuilder text = new StringBuilder();
        for (String part : codepoints.split("-")) {
            text.appendCodePoint(Integer.parseInt(part, 16));
        }
        char[] units = text.toString().toCharArray();
        GlyphVector shaped = font.layoutGlyphVector(CONTEXT, units, 0, units.length, Font.LAYOUT_LEFT_TO_RIGHT);
        int match = -1;
        for (int i = 0; i < shaped.getNumGlyphs(); i++) {
            int record = Arrays.binarySearch(baseGlyphs, shaped.getGlyphCode(i));
            if (record < 0 && shaped.getGlyphOutline(i).getBounds2D().isEmpty()) continue;
            if (match >= 0 || record < 0) return null;
            match = record;
        }
        if (match < 0) return null;
        int base = baseOffset + 6 * match;
        int first = unsigned(colors, base + 2);
        int count = unsigned(colors, base + 4);
        Shape[] shapes = new Shape[count];
        Rectangle2D bounds = null;
        for (int i = 0; i < count; i++) {
            int layerGlyph = unsigned(colors, layerOffset + 4 * (first + i));
            shapes[i] = font.createGlyphVector(CONTEXT, new int[]{layerGlyph}).getGlyphOutline(0);
            Rectangle2D part = shapes[i].getBounds2D();
            if (!part.isEmpty()) bounds = bounds == null ? part : bounds.createUnion(part);
        }
        if (bounds == null) return null;
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            double scale = (SIZE - 4) / Math.max(bounds.getWidth(), bounds.getHeight());
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate(SIZE / 2.0, SIZE / 2.0);
            g.scale(scale, scale);
            g.translate(-bounds.getCenterX(), -bounds.getCenterY());
            for (int i = 0; i < count; i++) {
                int entry = unsigned(colors, layerOffset + 4 * (first + i) + 2);
                if (entry != 0xffff && entry >= paletteLength) return null;
                int bgra = entry == 0xffff ? 0x282828ff : palettes.getInt(paletteOffset + 4 * entry);
                // Palette byte order is blue, green, red, alpha.
                g.setColor(new Color((bgra >>> 8) & 0xff, (bgra >>> 16) & 0xff, bgra >>> 24, bgra & 0xff));
                g.fill(shapes[i]);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private static int unsigned(ByteBuffer buffer, int offset) {
        return Short.toUnsignedInt(buffer.getShort(offset));
    }

    private static ByteBuffer table(ByteBuffer file, int tag) {
        for (int index = 0; index < unsigned(file, 4); index++) {
            int entry = 12 + index * 16;
            if (file.getInt(entry) == tag) {
                ByteBuffer bytes = file.duplicate();
                int offset = file.getInt(entry + 8);
                bytes.position(offset);
                bytes.limit(offset + file.getInt(entry + 12));
                return bytes.slice();
            }
        }
        throw new IllegalArgumentException("Missing color font table");
    }
}
