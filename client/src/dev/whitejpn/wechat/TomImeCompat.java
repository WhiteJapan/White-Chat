package dev.whitejpn.wechat;

import java.util.concurrent.Callable;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;

/** TOM consults this provider before opening its own IME session. */
public final class TomImeCompat {
    private static boolean registered;
    private static volatile boolean suppressed = true;
    private static final Callable<Boolean> ACTIVE = () -> suppressed;
    private static volatile NativeSession nativeSession;
    private static volatile boolean composing;

    private static final class NativeSession {
        final long hwnd;
        final Thread owner;
        NativeSession(long hwnd) {
            this.hwnd = hwnd;
            this.owner = Thread.currentThread();
        }
    }

    public interface Imm extends StdCallLibrary {
        Pointer ImmGetContext(Pointer hwnd);
        boolean ImmReleaseContext(Pointer hwnd, Pointer context);
        boolean ImmGetOpenStatus(Pointer context);
        boolean ImmGetConversionStatus(Pointer context, IntByReference conversion, IntByReference sentence);
        int ImmGetCompositionStringW(Pointer context, int index, Pointer buffer, int size);
    }

    private static final class NativeMode {
        static final Imm IMM = Native.load("imm32", Imm.class);
    }

    /** Called by the TOM native update on the actual SDL window thread. */
    public static void noteNativeTarget(long hwnd, int target, boolean success) {
        if (!success || target == 0 || hwnd == 0 || suppressed) {
            clearNativeTarget(hwnd);
            return;
        }
        NativeSession current = nativeSession;
        if (current == null || current.hwnd != hwnd || current.owner != Thread.currentThread()) {
            nativeSession = new NativeSession(hwnd);
            composing = false;
            System.out.println("[WhiteChat] TOM native IME owns text input; SDL raw-key guard active.");
        }
    }

    public static void clearNativeTarget(long hwnd) {
        NativeSession current = nativeSession;
        if (current != null && (hwnd == 0 || current.hwnd == hwnd)) {
            nativeSession = null;
            composing = false;
        }
    }

    public static void noteComposition(long hwnd, String text) {
        NativeSession current = nativeSession;
        if (current != null && current.hwnd == hwnd) composing = text != null && !text.isEmpty();
    }

    private static boolean nativeJapaneseMode(NativeSession session) {
        if (session == null || nativeSession != session || suppressed) return false;
        if (composing) return true;
        try {
            Imm imm = NativeMode.IMM;
            Pointer hwnd = new Pointer(session.hwnd);
            Pointer context = imm.ImmGetContext(hwnd);
            if (context == null) return composing;
            try {
                if (imm.ImmGetCompositionStringW(context, 0x0008, null, 0) > 0) return true;
                if (!imm.ImmGetOpenStatus(context)) return false;
                IntByReference conversion = new IntByReference();
                return !imm.ImmGetConversionStatus(context, conversion, null)
                        || (conversion.getValue() & 0x0001) != 0;
            } finally {
                imm.ImmReleaseContext(hwnd, context);
            }
        } catch (RuntimeException | LinkageError failure) {
            // If IMM status is unavailable, rely on TOM's observed composition state.
            return composing;
        }
    }

    static boolean isPrintableSdlKey(int keycode, int modifiers, int shortcutMask) {
        return keycode >= 32 && keycode <= 126 && (modifiers & shortcutMask) == 0;
    }

    /** SDL's event filter runs on the window owner for real keyboard events. */
    static boolean rejectSdlKey(int keycode, int modifiers, int shortcutMask) {
        NativeSession session = nativeSession;
        return !suppressed && session != null && session.owner == Thread.currentThread()
                && isPrintableSdlKey(keycode, modifiers, shortcutMask)
                && nativeJapaneseMode(session);
    }

    /** Fallback for raw keyboard events injected after SDL's native event filter. */
    public static boolean rejectRawCharacter(char character, int key) {
        NativeSession session = nativeSession;
        if (suppressed || session == null || key == 0 || character < 32 || character > 126) return false;
        return SdlWindowAccess.onWindowThread(() -> nativeJapaneseMode(session), composing);
    }


    static boolean available() { return registered; }
    public static boolean isSuppressed() { return registered && suppressed; }

    static void suppress(boolean value) {
        suppressed = value;
        if (value) clearNativeTarget(0);
        if (registered && value) {
            try {
                Class<?> bridge = Class.forName("com.trainop.management.ime.client.VanillaTextImeBridge",
                        false, TomImeCompat.class.getClassLoader());
                bridge.getMethod("reloadClientRuntime").invoke(null);
                System.out.println("[WhiteChat] TOM IME session released.");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                System.err.println("[WhiteChat] TOM IME release failed: " + failure);
            }
        }
    }

    /** Honor an explicit TOM selection; never change other TOM preferences. */
    static void enableOwnSetting() {
        if (!registered) return;
        try {
            Class<?> client = Class.forName("com.trainop.management.settings.client.TOMSettingsClient");
            Object store = client.getMethod("getStore").invoke(null);
            Object settings = store.getClass().getMethod("snapshot").invoke(store);
            if (!(Boolean) settings.getClass().getMethod("isJapaneseInputEnabled").invoke(settings)) {
                Object enabled = settings.getClass().getMethod("withJapaneseInputEnabled", boolean.class)
                        .invoke(settings, true);
                if (!Boolean.TRUE.equals(store.getClass().getMethod("save", settings.getClass()).invoke(store, enabled))) {
                    System.err.println("[WhiteChat] TOM IME setting could not be saved.");
                }
            }
            System.out.println("[WhiteChat] TOM IME selected; restarting Minecraft may be required.");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            System.err.println("[WhiteChat] Could not enable TOM's own IME setting: " + failure);
        }
    }

    static void register() {
        try {
            Class<?> service = Class.forName("com.trainop.management.ime.client.TOMImeService",
                    false, TomImeCompat.class.getClassLoader());
            Object accepted = service.getMethod("registerExternalInputProvider", String.class, Callable.class)
                    .invoke(null, "WhiteChat", ACTIVE);
            if (Boolean.TRUE.equals(accepted)) {
                registered = true;
                System.out.println("[WhiteChat] Registered as TrainOperationManage external IME provider.");
            } else {
                System.err.println("[WhiteChat] TrainOperationManage declined IME registration.");
            }
        } catch (ClassNotFoundException absent) {
            // TOM is optional.
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            System.err.println("[WhiteChat] TrainOperationManage IME registration failed: " + failure);
        }
    }
}
