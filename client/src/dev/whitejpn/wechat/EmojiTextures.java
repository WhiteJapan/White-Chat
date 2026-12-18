package dev.whitejpn.wechat;

import java.awt.image.BufferedImage;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

final class EmojiTextures {
    private static final int TEXTURE_2D = 0x0de1;
    private static final int BLEND = 0x0be2;
    private static final int ALPHA_TEST = 0x0bc0;
    // Current color, enable flags, blending, and texture bindings.
    private static final int SAVED_STATE = 0x0001 | 0x2000 | 0x4000 | 0x40000;
    private static final int CACHE_LIMIT = 128;

    private final Map<Integer, Integer> textures = new LinkedHashMap<>(16, 0.75f, true);
    private final Object tessellator;
    private final Method push, pop, enable, disable, blend, bind, filter, delete;
    private final Method generate, upload, start, color, vertex, finish;

    EmojiTextures(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> gl;
        try {
            gl = Class.forName("org.lwjglx.opengl.GL11", false, loader);
        } catch (ClassNotFoundException absent) {
            gl = Class.forName("org.lwjgl.opengl.GL11", false, loader);
        }
        Class<?> attributes = gl, flags = gl, binding = gl, lifetime = gl, blending = gl;
        try {
            Class.forName("com.gtnewhorizons.angelica.glsm.GLStateManager", false, loader);
            attributes = angelica(loader, "GLSMAttribStack");
            flags = angelica(loader, "GLSMEnable");
            binding = angelica(loader, "GLSMTextures");
            lifetime = binding;
            blending = angelica(loader, "GLSMBlend");
        } catch (ClassNotFoundException missing) {
            if (!"com.gtnewhorizons.angelica.glsm.GLStateManager".equals(missing.getMessage())) {
                throw missing;
            }
        }
        push = attributes.getMethod("glPushAttrib", int.class);
        pop = attributes.getMethod("glPopAttrib");
        enable = flags.getMethod("glEnable", int.class);
        disable = flags.getMethod("glDisable", int.class);
        blend = blending.getMethod("glBlendFunc", int.class, int.class);
        bind = binding.getMethod("glBindTexture", int.class, int.class);
        filter = binding.getMethod("glTexParameteri", int.class, int.class, int.class);
        delete = lifetime.getMethod("glDeleteTextures", int.class);

        Class<?> util = Class.forName("net.minecraft.client.renderer.texture.TextureUtil", false, loader);
        generate = util.getMethod("func_110996_a");
        upload = util.getMethod("func_110989_a", int.class, BufferedImage.class, boolean.class, boolean.class);
        Class<?> tess = Class.forName("net.minecraft.client.renderer.Tessellator", false, loader);
        tessellator = tess.getField("field_78398_a").get(null);
        start = tess.getMethod("func_78382_b");
        color = tess.getMethod("func_78369_a", float.class, float.class, float.class, float.class);
        vertex = tess.getMethod("func_78374_a", double.class, double.class, double.class, double.class, double.class);
        finish = tess.getMethod("func_78381_a");
    }

    private static Class<?> angelica(ClassLoader loader, String name) throws ClassNotFoundException {
        return Class.forName("com.gtnewhorizons.angelica.glsm." + name, false, loader);
    }

    boolean contains(int glyph) {
        return textures.containsKey(glyph);
    }

    void draw(int glyph, BufferedImage original, int x, int y, int size, float alpha) {
        ChatBridge.call(push, null, SAVED_STATE);
        try {
            int texture = texture(glyph, original);
            ChatBridge.call(enable, null, TEXTURE_2D);
            ChatBridge.call(enable, null, BLEND);
            ChatBridge.call(disable, null, ALPHA_TEST);
            ChatBridge.call(blend, null, 0x0302, 0x0303);
            ChatBridge.call(bind, null, TEXTURE_2D, texture);
            ChatBridge.call(start, tessellator);
            ChatBridge.call(color, tessellator, 1f, 1f, 1f, alpha);
            point(x, y + size, 0, 1);
            point(x + size, y + size, 1, 1);
            point(x + size, y, 1, 0);
            point(x, y, 0, 0);
            ChatBridge.call(finish, tessellator);
        } finally {
            ChatBridge.call(pop, null);
        }
    }

    private int texture(int glyph, BufferedImage original) {
        Integer cached = textures.get(glyph);
        if (cached != null) {
            return cached;
        }
        int texture = (Integer) ChatBridge.call(generate, null);
        try {
            ChatBridge.call(upload, null, texture, original, true, true);
            ChatBridge.call(bind, null, TEXTURE_2D, texture);
            ChatBridge.call(filter, null, TEXTURE_2D, 0x2801, 0x2601);
            ChatBridge.call(filter, null, TEXTURE_2D, 0x2800, 0x2601);
        } catch (RuntimeException | LinkageError failure) {
            ChatBridge.call(delete, null, texture);
            throw failure;
        }
        textures.put(glyph, texture);
        if (textures.size() > CACHE_LIMIT) {
            Map.Entry<Integer, Integer> oldest = textures.entrySet().iterator().next();
            ChatBridge.call(delete, null, oldest.getValue());
            textures.remove(oldest.getKey());
        }
        return texture;
    }

    private void point(double x, double y, double u, double v) {
        ChatBridge.call(vertex, tessellator, x, y, 0d, u, v);
    }
}
