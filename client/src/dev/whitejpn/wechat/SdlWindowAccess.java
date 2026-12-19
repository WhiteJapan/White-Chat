package dev.whitejpn.wechat;

import java.lang.reflect.Method;
import java.util.concurrent.Callable;

/** Obtain the actual Win32 HWND (not the SDL_Window pointer) on SDL's owner thread. */
public final class SdlWindowAccess {
    private SdlWindowAccess() {}

    public static boolean available() { return SdlImeCompat.available(); }

    public static <T> T onWindowThread(Callable<T> task, T fallback) {
        try {
            return callOnWindowThread(task);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            if (!reported) {
                reported = true;
                System.err.println("[WhiteChat] SDL window operation failed: " + failure);
            }
            return fallback;
        }
    }

    private static volatile boolean reported;

    @SuppressWarnings("unchecked")
    public static <T> T callOnWindowThread(Callable<T> task) throws ReflectiveOperationException {
        return (T) ThreadMethods.EXEC.invoke(null, task);
    }

    private static final class ThreadMethods {
        static final Method EXEC = getExec();
        private static Method getExec() {
            try {
                return Class.forName("me.eigenraven.lwjgl3ify.client.MainThreadExec")
                        .getMethod("runOnMainThread", Callable.class);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot dispatch SDL window operations", e);
            }
        }
    }

    public static long hwnd() {
        return onWindowThread(SdlWindowAccess::hwndOnOwnerThread, 0L);
    }

    public static long hwndOnOwnerThread() throws ReflectiveOperationException {
        return hwndOf(sdlWindowOnOwnerThread());
    }

    public static long sdlWindowOnOwnerThread() throws ReflectiveOperationException {
        return ((Number) Class.forName("org.lwjglx.opengl.Display")
                .getMethod("getWindow").invoke(null)).longValue();
    }

    /** Last-resort context recovery. No SDL events are pumped while briefly probing the HIMC. */
    public static <T> T probeImeContext(Callable<T> read) throws Exception {
        long window = sdlWindowOnOwnerThread();
        if (window == 0 || !SdlSessionControl.blockStart()) return null;
        SdlSessionControl.NativeInput nativeInput = new SdlSessionControl.NativeInput();
        if (nativeInput.active(window)) return null;
        try {
            if (!nativeInput.apply(window, false, true)) return null;
            return read.call();
        } finally {
            if (!nativeInput.apply(window, true, true)) {
                throw new IllegalStateException("Could not stop SDL after recovering the IME context");
            }
        }
    }

    static long hwndOf(long window) throws ReflectiveOperationException {
        if (window == 0L) return 0L;
        Class<?> video = Class.forName("org.lwjgl.sdl.SDLVideo");
        int properties = ((Number) video.getMethod("SDL_GetWindowProperties", long.class)
                .invoke(null, window)).intValue();
        if (properties == 0) return 0L;
        String key = (String) video.getField("SDL_PROP_WINDOW_WIN32_HWND_POINTER").get(null);
        Method pointer = Class.forName("org.lwjgl.sdl.SDLProperties")
                .getMethod("SDL_GetPointerProperty", int.class, CharSequence.class, long.class);
        return ((Number) pointer.invoke(null, properties, key, 0L)).longValue();
    }
}
