package dev.whitejpn.wechat;

import java.lang.reflect.Method;

/** Keep lwjgl3ify's logical input depth intact while suspending the native SDL IME session. */
public final class SdlSessionControl {
    private static volatile boolean requested;
    private static volatile boolean stopped;
    private static volatile boolean failed;
    private static Backend backend;
    private static long nextCheck;

    private SdlSessionControl() {}

    public static boolean blockStart() { return requested; }
    public static boolean rawKeyboard() { return requested && stopped; }
    static boolean failed() { return failed; }

    static void apply(boolean value) {
        boolean wasRequested = requested;
        requested = value;
        if (value) {
            enforce();
        } else if (wasRequested) {
            reconcile(false);
        }
    }

    public static void enforce() {
        if (requested) reconcile(true);
    }

    public static void poll() {
        if (!requested) return;
        long now = System.nanoTime();
        if (now < nextCheck) return;
        nextCheck = now + 250_000_000L;
        enforce();
    }

    private static void reconcile(boolean disable) {
        try {
            if (backend == null) backend = new Backend();
            final Backend access = backend;
            access.onMainThread.invoke(null, (Runnable) () -> {
                try {
                    long window = ((Number) access.window.invoke(null)).longValue();
                    if (window == 0) return;
                    boolean logicalActive = (Boolean) access.logicalActive.invoke(null);
                    boolean before = access.nativeInput.active(window);
                    boolean result = access.nativeInput.apply(window, disable, logicalActive);
                    if (disable) {
                        if (before && result) {
                            ((StringBuilder) access.textBuffer.get(null)).setLength(0);
                        }
                        if (result && !stopped) System.out.println("[WhiteChat] SDL native IME session stopped.");
                        stopped = result;
                        failed = !result;
                    } else {
                        stopped = false;
                        failed = !result;
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    report(e);
                }
            });
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            report(e);
        }
    }

    private static void report(Throwable e) {
        if (!failed) System.err.println("[WhiteChat] SDL native session control failed: " + e);
        failed = true;
        stopped = false;
    }

    private static final class Backend {
        final Method window, logicalActive, onMainThread;
        final java.lang.reflect.Field textBuffer;
        final NativeInput nativeInput;

        Backend() throws ReflectiveOperationException {
            Class<?> display = Class.forName("org.lwjglx.opengl.Display");
            Class<?> handler = Class.forName("me.eigenraven.lwjgl3ify.client.TextFieldHandler");
            Class<?> thread = Class.forName("me.eigenraven.lwjgl3ify.client.MainThreadExec");
            window = display.getMethod("getWindow");
            logicalActive = handler.getMethod("isTextInputActive");
            textBuffer = handler.getField("textBuffer");
            onMainThread = thread.getMethod("runOnMainThread", Runnable.class);
            nativeInput = new NativeInput();
        }
    }

    /** Native operations isolated from Minecraft, also used by the SDL regression test. */
    static final class NativeInput {
        private final Method active, stop, start, clear, flush;
        private final int textInput, textEditing;

        NativeInput() throws ReflectiveOperationException {
            Class<?> keyboard = Class.forName("org.lwjgl.sdl.SDLKeyboard");
            Class<?> events = Class.forName("org.lwjgl.sdl.SDLEvents");
            active = keyboard.getMethod("SDL_TextInputActive", long.class);
            stop = keyboard.getMethod("SDL_StopTextInput", long.class);
            start = keyboard.getMethod("SDL_StartTextInput", long.class);
            clear = keyboard.getMethod("SDL_ClearComposition", long.class);
            flush = events.getMethod("SDL_FlushEvent", int.class);
            textInput = events.getField("SDL_EVENT_TEXT_INPUT").getInt(null);
            textEditing = events.getField("SDL_EVENT_TEXT_EDITING").getInt(null);
        }

        boolean active(long window) throws ReflectiveOperationException {
            return (Boolean) active.invoke(null, window);
        }

        boolean apply(long window, boolean disable, boolean logicalActive) throws ReflectiveOperationException {
            boolean before = active(window);
            if (disable && before) {
                clear.invoke(null, window);
                stop.invoke(null, window);
                flush.invoke(null, textInput);
                flush.invoke(null, textEditing);
            } else if (!disable && logicalActive && !before) {
                start.invoke(null, window);
            }
            return disable ? !active(window) : !logicalActive || active(window);
        }
    }
}
