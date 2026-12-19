package dev.whitejpn.wechat;

import com.sun.jna.Callback;
import com.sun.jna.CallbackReference;
import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;

import java.lang.reflect.Method;

/** Restrict SDL text events without disabling SDL keyboard input or modifying lwjgl3ify. */
final class SdlImeCompat {
    private static volatile boolean suppress;
    private static volatile boolean failed;
    private static Filter callback;
    private static final boolean AVAILABLE = SdlImeCompat.class.getClassLoader()
            .getResource("me/eigenraven/lwjgl3ify/client/TextFieldHandler.class") != null
            && SdlImeCompat.class.getClassLoader().getResource("org/lwjgl/sdl/SDLEvents.class") != null;

    // SDL3 SDL_EventFilter returns C bool (one byte), with the default C calling convention.
    public interface Filter extends Callback {
        byte invoke(Pointer userdata, Pointer event);
    }

    static boolean available() { return AVAILABLE; }
    static boolean failed() { return failed || SdlSessionControl.failed(); }
    static boolean filterFailed() { return failed; }

    static synchronized void suppress(boolean value) {
        if (AVAILABLE) SdlSessionControl.apply(value);
        KeyboardTextRestriction.setEnabled(value && AVAILABLE);
        suppressEvents(value);
    }

    static synchronized void suppressEvents(boolean value) {
        suppress = value;
        if (!value || !AVAILABLE || callback != null || failed) return;
        try {
            install();
            System.out.println("[WhiteChat] SDL text filter installed.");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            failed = true;
            suppress = false;
            System.err.println("[WhiteChat] Could not install SDL text filter: " + failure);
        }
    }

    private static void install() throws ReflectiveOperationException {
        Class<?> events = Class.forName("org.lwjgl.sdl.SDLEvents");
        Class<?> text = Class.forName("org.lwjgl.sdl.SDL_TextInputEvent");
        final int textInput = events.getField("SDL_EVENT_TEXT_INPUT").getInt(null);
        final int textEditing = events.getField("SDL_EVENT_TEXT_EDITING").getInt(null);
        final int keyDown = events.getField("SDL_EVENT_KEY_DOWN").getInt(null);
        Class<?> keyboardEvent = Class.forName("org.lwjgl.sdl.SDL_KeyboardEvent");
        final int keyOffset = keyboardEvent.getField("KEY").getInt(null);
        final int modOffset = keyboardEvent.getField("MOD").getInt(null);
        Class<?> keycode = Class.forName("org.lwjgl.sdl.SDLKeycode");
        final int shortcutMask = keycode.getField("SDL_KMOD_CTRL").getInt(null)
                | keycode.getField("SDL_KMOD_ALT").getInt(null) | keycode.getField("SDL_KMOD_GUI").getInt(null);
        final int textTypeOffset = text.getField("TYPE").getInt(null);
        final int textPointerOffset = text.getField("TEXT").getInt(null);
        Method get = events.getMethod("nSDL_GetEventFilter", long.class, long.class);
        Method set = events.getMethod("nSDL_SetEventFilter", long.class, long.class);
        try (Memory filterOut = new Memory(Native.POINTER_SIZE);
             Memory userdataOut = new Memory(Native.POINTER_SIZE)) {
            filterOut.clear();
            userdataOut.clear();
            boolean hasPrevious = Boolean.TRUE.equals(get.invoke(null, Pointer.nativeValue(filterOut),
                    Pointer.nativeValue(userdataOut)));
            Pointer previousPointer = hasPrevious ? filterOut.getPointer(0) : null;
            final Pointer previousUserdata = hasPrevious ? userdataOut.getPointer(0) : null;
            final Function previous = previousPointer == null ? null : Function.getFunction(previousPointer);
            Filter filter = (userdata, event) -> {
                // SDL may call this on a different thread. No Minecraft calls are made here.
                if (suppress && event != null) {
                    int type = event.getInt(textTypeOffset);
                    if (type == textInput) {
                        // Once native SDL input is stopped, ASCII comes from raw keys only.
                        if (SdlSessionControl.rawKeyboard()) return 0;
                        Pointer bytes = event.getPointer(textPointerOffset);
                        if (bytes != null && !ascii(bytes)) return 0;
                    } else if (type == textEditing) {
                        return 0;
                    } else if (type == keyDown && TomImeCompat.rejectSdlKey(event.getInt(keyOffset),
                            Short.toUnsignedInt(event.getShort(modOffset)), shortcutMask)) {
                        return 0;
                    }
                }
                return previous == null ? (byte) 1
                        : ((Number) previous.invoke(byte.class, new Object[]{previousUserdata, event})).byteValue();
            };
            // Retain the callback for the entire lifetime of SDL.
            callback = filter;
            set.invoke(null, Pointer.nativeValue(CallbackReference.getFunctionPointer(filter)), 0L);
        }
    }

    // SDL supplies a NUL-terminated UTF-8 string. ASCII bytes are valid single-byte code points.
    private static boolean ascii(Pointer text) {
        for (long i = 0; ; i++) {
            byte b = text.getByte(i);
            if (b == 0) return true;
            if (b < 0) return false;
        }
    }
}
