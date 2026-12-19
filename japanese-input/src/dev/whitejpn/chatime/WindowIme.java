package dev.whitejpn.chatime;

import com.sun.jna.IntegerType;
import com.sun.jna.Memory;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;

import java.lang.reflect.Method;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import dev.whitejpn.wechat.SdlWindowAccess;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.function.Consumer;

public final class WindowIme {
    private static final Logger LOGGER = Logger.getLogger("JapaneseChatInput");
    private static final int WM_NCDESTROY = 0x0082;
    private static final int WM_SETFOCUS = 0x0007;
    private static final int WM_KILLFOCUS = 0x0008;
    private static final int WM_KEYDOWN = 0x0100;
    private static final int WM_CHAR = 0x0102;
    private static final int WM_UNICHAR = 0x0109;
    private static final int UNICODE_NOCHAR = 0xffff;
    private static final int WM_IME_STARTCOMPOSITION = 0x010D;
    private static final int WM_IME_ENDCOMPOSITION = 0x010E;
    private static final int WM_IME_COMPOSITION = 0x010F;
    private static final int WM_IME_SETCONTEXT = 0x0281;
    private static final int WM_IME_NOTIFY = 0x0282;
    private static final int WM_IME_CHAR = 0x0286;
    private static final int VK_PROCESSKEY = 0xE5;
    private static final int IACE_DEFAULT = 0x0010;
    private static final int GCS_RESULTSTR = 0x0800;
    private static final int GCS_RESULTREADSTR = 0x0200;
    private static final int GCS_RESULTREADCLAUSE = 0x0400;
    private static final int GCS_RESULTCLAUSE = 0x1000;
    private static final int GCS_COMPSTR = 0x0008;
    private static final int GCS_CURSORPOS = 0x0080;
    private static final int COMPOSITION_FLAGS = 0x01BF;
    private static final int ISC_SHOWUICOMPOSITIONWINDOW = 0x80000000;
    private static final int IMN_OPENCANDIDATE = 0x0005;
    private static final int IME_CMODE_NATIVE = 0x0001;
    private static final int NI_COMPOSITIONSTR = 0x0015;
    private static final int CPS_CANCEL = 0x0004;
    private static final int CFS_POINT = 0x0002;
    private static final int CFS_EXCLUDE = 0x0080;
    private static final Word ZERO = new Word();

    private final Controls controls = Native.load("comctl32", Controls.class);
    private final Imm imm = Native.load("imm32", Imm.class);
    private final User user = Native.load("user32", User.class);
    interface WindowAccess {
        long hwnd() throws ReflectiveOperationException;
        <T> T run(Callable<T> operation) throws ReflectiveOperationException;
        default Pointer recoverContext(Callable<Pointer> read) throws Exception { return null; }
    }

    private final WindowAccess access;
    private final boolean sdl;
    // CrossTie Beta1 redirects Method.invoke in attach() and shadows this exact field.
    // Retain the real legacy reflection contract; SDL uses the owner-thread access path instead.
    private final Method getWindow;
    private final Method displayImplementation;
    private final ConcurrentLinkedQueue<String> commits = new ConcurrentLinkedQueue<>();
    private static volatile boolean nativeSdlReady;
    private final SubclassProc callback = this::message;
    private final Consumer<String> accept;
    private final Memory caret = new Memory(28);
    private final Memory candidate = new Memory(32);
    private final Memory clientRect = new Memory(16);
    private final IntByReference conversion = new IntByReference();
    private volatile Pointer window;
    private Pointer ownedContext;
    private Pointer suspendedWindow;
    private Pointer suspendedContext;
    private boolean warnedAboutContext;
    private long nextContextProbe;
    private boolean nativeCaret;
    private volatile boolean composing;
    private volatile String preview = "";
    private volatile int previewCursor;
    private boolean closing;
    private char pendingHighSurrogate;
    private boolean reopenIme;
    private int caretX = -1;
    private int caretY = -1;
    private int inputTop;
    private int inputBottom;
    private int inputRight;

    public WindowIme(Consumer<String> accept) throws ReflectiveOperationException {
        this(accept, createAccess(), SdlWindowAccess.available());
    }

    WindowIme(Consumer<String> accept, WindowAccess access, boolean sdl) {
        this.accept = accept;
        this.access = access;
        this.sdl = sdl;
        if (access instanceof LegacyWindowAccess) {
            LegacyWindowAccess legacy = (LegacyWindowAccess) access;
            this.getWindow = legacy.getWindow;
            this.displayImplementation = legacy.displayImplementation;
        } else {
            this.getWindow = null;
            this.displayImplementation = null;
        }
        caret.clear();
        caret.setInt(0, CFS_POINT);
        candidate.clear();
        candidate.setInt(4, CFS_EXCLUDE);
    }

    private static WindowAccess createAccess() throws ReflectiveOperationException {
        if (SdlWindowAccess.available()) {
            return new WindowAccess() {
                public long hwnd() throws ReflectiveOperationException { return SdlWindowAccess.hwndOnOwnerThread(); }
                public <T> T run(Callable<T> operation) throws ReflectiveOperationException {
                    return SdlWindowAccess.callOnWindowThread(operation);
                }
                public Pointer recoverContext(Callable<Pointer> read) throws Exception {
                    return SdlWindowAccess.probeImeContext(read);
                }
            };
        }
        return new LegacyWindowAccess();
    }

    private static final class LegacyWindowAccess implements WindowAccess {
        final Method displayImplementation;
        final Method getWindow;

        LegacyWindowAccess() throws ReflectiveOperationException {
            Class<?> display = Class.forName("org.lwjgl.opengl.Display");
            displayImplementation = display.getDeclaredMethod("getImplementation");
            displayImplementation.setAccessible(true);
            Object implementation = displayImplementation.invoke(null);
            getWindow = implementation.getClass().getDeclaredMethod("getHwnd");
            getWindow.setAccessible(true);
        }

        public long hwnd() throws ReflectiveOperationException {
            return (Long) getWindow.invoke(displayImplementation.invoke(null));
        }

        public <T> T run(Callable<T> operation) throws ReflectiveOperationException {
            try { return operation.call(); }
            catch (ReflectiveOperationException e) { throw e; }
            catch (Exception e) { throw new IllegalStateException(e); }
        }
    }

    public boolean attach() throws ReflectiveOperationException {
        // CrossTie can redirect these legacy invocations, but neither is reached on SDL.
        if (!sdl && getWindow != null) {
            return attachNative((Long) getWindow.invoke(displayImplementation.invoke(null)));
        }
        return access.run(() -> attachNative(access.hwnd()));
    }

    private boolean attachNative(long hwnd) {
        if (hwnd == 0) {
            return false;
        }
        Pointer next = new Pointer(hwnd);
        if (next.equals(window)) {
            // SDL can discard the association when focus changes. Restore it if necessary.
            if (sdl) ensureContext(next);
            return true;
        }
        detachNative();
        if (!controls.SetWindowSubclass(next, callback, ZERO, ZERO)) {
            throw new IllegalStateException("Could not attach to the Minecraft window");
        }
        window = next;
        nextContextProbe = 0;
        caretX = -1;
        caretY = -1;
        if (next.equals(user.GetFocus())) {
            createCaret(next);
        }
        ensureContext(next);
        if (sdl && !nativeSdlReady) {
            nativeSdlReady = true;
            LOGGER.info("WhiteChat native Windows IME window hook attached (SDL input stopped).");
        }
        return true;
    }

    private void ensureContext(Pointer next) {
        Pointer context = imm.ImmGetContext(next);
        boolean recovered = context == null;
        if (context == null && next.equals(suspendedWindow)) {
            imm.ImmAssociateContext(next, suspendedContext);
            context = imm.ImmGetContext(next);
        }
        suspendedWindow = null;
        suspendedContext = null;
        if (context == null && ownedContext != null) {
            imm.ImmAssociateContext(next, ownedContext);
            context = imm.ImmGetContext(next);
        }
        if (context == null && imm.ImmAssociateContextEx(next, null, IACE_DEFAULT)) {
            context = imm.ImmGetContext(next);
        }
        if (context == null && sdl && System.nanoTime() - nextContextProbe >= 0) {
            nextContextProbe = System.nanoTime() + 5_000_000_000L;
            try {
                Pointer original = access.recoverContext(() -> {
                    Pointer handle = imm.ImmGetContext(next);
                    if (handle != null) imm.ImmReleaseContext(next, handle);
                    return handle;
                });
                if (original != null) {
                    imm.ImmAssociateContext(next, original);
                    context = imm.ImmGetContext(next);
                }
            } catch (Exception failure) {
                LOGGER.log(Level.WARNING, "Could not recover the existing Windows IME context", failure);
            }
        }
        if (context == null && ownedContext == null) {
            ownedContext = imm.ImmCreateContext();
            if (ownedContext != null) {
                imm.ImmAssociateContext(next, ownedContext);
                context = imm.ImmGetContext(next);
            }
        }
        if (context == null && !warnedAboutContext) {
            warnedAboutContext = true;
            LOGGER.warning("Windows did not provide an IME context for the Minecraft window");
        }
        if (context != null) {
            try {
                if (reopenIme && recovered) imm.ImmSetOpenStatus(context, true);
            } finally {
                imm.ImmReleaseContext(next, context);
            }
        }
    }

    public static boolean nativeSdlReady() { return nativeSdlReady; }

    public void drainCommits() {
        for (String value; (value = commits.poll()) != null;) accept.accept(value);
    }

    private void emit(String value) {
        if (sdl) commits.add(value);
        else accept.accept(value);
    }

    public void detach() {
        runUnchecked(() -> { detachNative(); return null; });
        commits.clear();
    }

    private <T> T runUnchecked(Callable<T> operation) {
        try { return access.run(operation); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException("Native IME window operation failed", e); }
    }

    private void detachNative() {
        Pointer hwnd = window;
        if (hwnd == null) {
            return;
        }
        closing = true;
        try {
            Pointer context = imm.ImmGetContext(hwnd);
            if (context != null) {
                try {
                    reopenIme = imm.ImmGetOpenStatus(context);
                    imm.ImmNotifyIME(context, NI_COMPOSITIONSTR, CPS_CANCEL, 0);
                } finally {
                    imm.ImmReleaseContext(hwnd, context);
                }
            }
        } finally {
            destroyCaret();
            // Windows must stop routing movement keys through the IME after the editor closes.
            Pointer previous = imm.ImmAssociateContext(hwnd, null);
            if (previous != null && !previous.equals(ownedContext)) {
                suspendedWindow = hwnd;
                suspendedContext = previous;
            }
            destroyOwnedContext();
            controls.RemoveWindowSubclass(hwnd, callback, ZERO);
            window = null;
            if (sdl) nativeSdlReady = false;
            endComposition();
            commits.clear();
            closing = false;
        }
    }

    private void destroyOwnedContext() {
        if (ownedContext != null) {
            imm.ImmDestroyContext(ownedContext);
            ownedContext = null;
        }
    }

    public boolean isComposing() {
        return composing;
    }

    public String preview() {
        return preview;
    }

    public int previewCursor() {
        return previewCursor;
    }

    public String inputMode() {
        return runUnchecked(this::inputModeNative);
    }

    private String inputModeNative() {
        if (window == null) {
            return null;
        }
        Pointer context = imm.ImmGetContext(window);
        if (context == null) {
            return null;
        }
        try {
            if (!imm.ImmGetOpenStatus(context)
                    || (imm.ImmGetConversionStatus(context, conversion, null)
                    && (conversion.getValue() & IME_CMODE_NATIVE) == 0)) {
                return "A";
            }
            return (Pointer.nativeValue(user.GetKeyboardLayout(0)) & 0xffff) == 0x0411 ? "\u3042" : "IME";
        } finally {
            imm.ImmReleaseContext(window, context);
        }
    }

    private void endComposition() {
        composing = false;
        preview = "";
        previewCursor = 0;
        pendingHighSurrogate = 0;
    }

    public void position(int x, int y, int rowTop, int rowBottom, int guiWidth, int guiHeight) {
        runUnchecked(() -> { positionNative(x, y, rowTop, rowBottom, guiWidth, guiHeight); return null; });
    }

    private void positionNative(int x, int y, int rowTop, int rowBottom, int guiWidth, int guiHeight) {
        if (window == null || guiWidth < 1 || guiHeight < 1 || !user.GetClientRect(window, clientRect)) {
            return;
        }
        int clientWidth = clientRect.getInt(8);
        int clientHeight = clientRect.getInt(12);
        if (clientWidth < 1 || clientHeight < 1) {
            return;
        }
        int nextX = Math.max(0, Math.min(clientWidth - 1, x * clientWidth / guiWidth));
        int nextY = Math.max(0, Math.min(clientHeight - 1, y * clientHeight / guiHeight));
        int nextTop = Math.max(0, Math.min(nextY, rowTop * clientHeight / guiHeight));
        int nextBottom = Math.min(clientHeight, Math.max(nextY + 1,
                (rowBottom * clientHeight + guiHeight - 1) / guiHeight));
        if (nextX != caretX || nextY != caretY || inputTop != nextTop
                || inputBottom != nextBottom || inputRight != clientWidth) {
            caretX = nextX;
            caretY = nextY;
            inputTop = nextTop;
            inputBottom = nextBottom;
            inputRight = clientWidth;
            if (nativeCaret) {
                user.SetCaretPos(caretX, caretY);
            }
            positionComposition(window);
        }
    }

    private void createCaret(Pointer hwnd) {
        if (!nativeCaret && user.CreateCaret(hwnd, null, 1, 12)) {
            nativeCaret = true;
            if (caretX >= 0 && caretY >= 0) {
                user.SetCaretPos(caretX, caretY);
            }
        }
    }

    private void destroyCaret() {
        if (nativeCaret) {
            user.DestroyCaret();
            nativeCaret = false;
        }
    }

    private void positionComposition(Pointer hwnd) {
        if (caretX < 0 || caretY < 0) {
            return;
        }
        Pointer context = imm.ImmGetContext(hwnd);
        if (context == null) {
            return;
        }
        try {
            caret.setInt(4, caretX);
            caret.setInt(8, caretY);
            imm.ImmSetCompositionWindow(context, caret);
            candidate.setInt(8, caretX);
            candidate.setInt(12, caretY);
            // Keep the entire input row clear even when Windows shifts the popup horizontally.
            candidate.setInt(16, 0);
            candidate.setInt(20, inputTop);
            candidate.setInt(24, inputRight);
            candidate.setInt(28, inputBottom);
            imm.ImmSetCandidateWindow(context, candidate);
        } finally {
            imm.ImmReleaseContext(hwnd, context);
        }
    }

    private Word message(Pointer hwnd, int message, Word wParam, Word lParam, Word id, Word data) {
        try {
            switch (message) {
                case WM_NCDESTROY:
                    destroyCaret();
                    if (ownedContext != null) {
                        imm.ImmAssociateContext(hwnd, null);
                        destroyOwnedContext();
                    }
                    controls.RemoveWindowSubclass(hwnd, callback, id);
                    window = null;
                    if (sdl) nativeSdlReady = false;
                    commits.clear();
                    endComposition();
                    break;
                case WM_KILLFOCUS:
                    destroyCaret();
                    endComposition();
                    break;
                case WM_SETFOCUS:
                    if (sdl) {
                        Word result = controls.DefSubclassProc(hwnd, message, wParam, lParam);
                        if (hwnd.equals(window)) {
                            ensureContext(hwnd);
                            createCaret(hwnd);
                            positionComposition(hwnd);
                        }
                        return result;
                    }
                    createCaret(hwnd);
                    positionComposition(hwnd);
                    break;
                case WM_KEYDOWN:
                    int key = wParam.intValue();
                    // Windows has already handed VK_PROCESSKEY to the IME.
                    if (key == VK_PROCESSKEY || (composing && isCompositionKey(key))) {
                        return ZERO;
                    }
                    break;
                case WM_CHAR:
                    if (!closing && user.IsWindowUnicode(hwnd)) {
                        char character = (char) wParam.intValue();
                        if (acceptPickerCharacter(character)) return ZERO;
                        // SDL text-input is stopped; handle direct Unicode (e.g. Windows emoji picker).
                        if (sdl && character >= 128 && !Character.isISOControl(character) && character != '\u00a7') {
                            emit(String.valueOf(character));
                            return ZERO;
                        }
                    }
                    break;
                case WM_UNICHAR:
                    int code = wParam.intValue();
                    if (code == UNICODE_NOCHAR) {
                        return new Word(1);
                    }
                    if (!closing && Character.isSupplementaryCodePoint(code)) {
                        pendingHighSurrogate = 0;
                        emit(new String(Character.toChars(code)));
                        return ZERO;
                    }
                    break;
                case WM_IME_ENDCOMPOSITION:
                    endComposition();
                    if (sdl) return ZERO;
                    break;
                case WM_IME_STARTCOMPOSITION:
                    composing = true;
                    positionComposition(hwnd);
                    if (sdl) return ZERO;
                    break;
                case WM_IME_SETCONTEXT:
                    if (!closing && wParam.intValue() != 0) {
                        return controls.DefSubclassProc(hwnd, message, wParam,
                                new Word(lParam.longValue() & ~Integer.toUnsignedLong(ISC_SHOWUICOMPOSITIONWINDOW)));
                    }
                    break;
                case WM_IME_NOTIFY:
                    if (wParam.intValue() == IMN_OPENCANDIDATE) {
                        positionComposition(hwnd);
                    }
                    break;
                case WM_IME_CHAR:
                    if (user.IsWindowUnicode(hwnd)) {
                        if (!closing) {
                            emit(String.valueOf((char) wParam.intValue()));
                        }
                        return ZERO;
                    }
                    break;
                case WM_IME_COMPOSITION:
                    int remaining = handleComposition(hwnd, lParam.intValue());
                    return remaining == 0 ? ZERO
                            : controls.DefSubclassProc(hwnd, message, wParam, new Word(remaining));
                default:
                    break;
            }
        } catch (RuntimeException error) {
            LOGGER.log(Level.WARNING, "Could not process a Windows IME message", error);
        }
        return controls.DefSubclassProc(hwnd, message, wParam, lParam);
    }

    private boolean acceptPickerCharacter(char character) {
        if (Character.isHighSurrogate(character)) {
            pendingHighSurrogate = character;
            return true;
        }
        char high = pendingHighSurrogate;
        pendingHighSurrogate = 0;
        if (Character.isLowSurrogate(character)) {
            if (high != 0) {
                emit(new String(new char[]{high, character}));
            }
            return true;
        }
        if (character == '\u2764' || character == '\u2728' || character == '\ufe0f') {
            emit(String.valueOf(character));
            return true;
        }
        return false;
    }

    private static boolean isCompositionKey(int key) {
        switch (key) {
            case 0x08: // Backspace
            case 0x09: // Tab
            case 0x0D: // Enter
            case 0x1B: // Escape
            case 0x20: // Space
            case 0x21: // Page Up
            case 0x22: // Page Down
            case 0x23: // End
            case 0x24: // Home
            case 0x25: // Left
            case 0x26: // Up
            case 0x27: // Right
            case 0x28: // Down
            case 0x2E: // Delete
                return true;
            default:
                return false;
        }
    }

    private int handleComposition(Pointer hwnd, int flags) {
        if (closing || flags == 0) {
            endComposition();
            return 0;
        }
        Pointer context = imm.ImmGetContext(hwnd);
        if (context == null) {
            return flags;
        }
        try {
            if ((flags & GCS_RESULTSTR) != 0) {
                String result = readString(context, GCS_RESULTSTR);
                if (result != null) {
                    // Keep routing the confirm key to the IME until END or the next composition.
                    preview = "";
                    previewCursor = 0;
                    if (!result.isEmpty()) {
                        emit(result);
                    }
                    flags &= ~(GCS_RESULTSTR | GCS_RESULTCLAUSE | GCS_RESULTREADSTR | GCS_RESULTREADCLAUSE);
                }
            }
            if ((flags & COMPOSITION_FLAGS) != 0) {
                String text = (flags & GCS_COMPSTR) != 0 ? readString(context, GCS_COMPSTR) : preview;
                if (text != null) {
                    preview = text.replace('\u00a7', '\ufffd');
                    composing = true;
                    int offset = imm.ImmGetCompositionStringW(context, GCS_CURSORPOS, null, 0);
                    previewCursor = offset < 0 ? preview.length() : Math.min(offset, preview.length());
                    return flags & ~COMPOSITION_FLAGS;
                }
            }
            return flags;
        } finally {
            imm.ImmReleaseContext(hwnd, context);
        }
    }

    private String readString(Pointer context, int type) {
        int size = imm.ImmGetCompositionStringW(context, type, null, 0);
        if (size == 0) {
            return "";
        }
        if (size < 0 || (size & 1) != 0) {
            return null;
        }
        try (Memory buffer = new Memory(size)) {
            int bytes = imm.ImmGetCompositionStringW(context, type, buffer, size);
            return bytes >= 0 && bytes <= size && (bytes & 1) == 0
                    ? new String(buffer.getCharArray(0, bytes / 2)) : null;
        }
    }

    public static final class Word extends IntegerType {
        public Word() { this(0); }
        public Word(long value) { super(Native.POINTER_SIZE, value); }
    }

    public interface SubclassProc extends StdCallLibrary.StdCallCallback {
        Word invoke(Pointer hwnd, int message, Word wParam, Word lParam, Word id, Word data);
    }

    public interface Controls extends StdCallLibrary {
        boolean SetWindowSubclass(Pointer hwnd, SubclassProc callback, Word id, Word data);
        Word DefSubclassProc(Pointer hwnd, int message, Word wParam, Word lParam);
        boolean RemoveWindowSubclass(Pointer hwnd, SubclassProc callback, Word id);
    }

    public interface Imm extends StdCallLibrary {
        Pointer ImmGetContext(Pointer hwnd);
        boolean ImmAssociateContextEx(Pointer hwnd, Pointer context, int flags);
        Pointer ImmCreateContext();
        Pointer ImmAssociateContext(Pointer hwnd, Pointer context);
        boolean ImmDestroyContext(Pointer context);
        boolean ImmReleaseContext(Pointer hwnd, Pointer context);
        boolean ImmGetOpenStatus(Pointer context);
        boolean ImmGetConversionStatus(Pointer context, IntByReference conversion, IntByReference sentence);
        boolean ImmSetOpenStatus(Pointer context, boolean open);
        boolean ImmNotifyIME(Pointer context, int action, int index, int value);
        boolean ImmSetCompositionWindow(Pointer context, Pointer compositionForm);
        boolean ImmSetCandidateWindow(Pointer context, Pointer candidateForm);
        int ImmGetCompositionStringW(Pointer context, int index, Pointer buffer, int size);
    }

    public interface User extends StdCallLibrary {
        boolean GetClientRect(Pointer hwnd, Pointer rect);
        boolean IsWindowUnicode(Pointer hwnd);
        Pointer GetFocus();
        Pointer GetKeyboardLayout(int thread);
        boolean CreateCaret(Pointer hwnd, Pointer bitmap, int width, int height);
        boolean SetCaretPos(int x, int y);
        boolean DestroyCaret();
    }
}
