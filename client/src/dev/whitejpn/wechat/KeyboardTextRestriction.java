package dev.whitejpn.wechat;

/** Preserve raw ASCII keyboard input while SDL IME is suspended. */
public final class KeyboardTextRestriction {
    private static volatile boolean enabled;
    private static final ThreadLocal<Scope> SCOPE = new ThreadLocal<>();
    private static boolean reported;

    private KeyboardTextRestriction() {}

    public static final class Scope {
        final boolean restrict;
        final char character;
        Scope(boolean restrict, char character) {
            this.restrict = restrict;
            this.character = character;
        }
    }

    static void setEnabled(boolean value) {
        enabled = value;
        if (!value) reported = false;
    }

    public static Scope enter(char character) {
        Scope previous = SCOPE.get();
        if (enabled) {
            // Vanilla GuiTextField handles clipboard paste using character 22.
            SCOPE.set(new Scope(character != 22 && (previous == null || previous.restrict), character));
        }
        return previous;
    }

    /** Native WhiteChat commits are not SDL keyboard events, even inside a key hook. */
    public static Scope enterNativeCommit() {
        Scope previous = SCOPE.get();
        SCOPE.set(new Scope(false, (char) 0));
        return previous;
    }

    public static void exit(Scope previous) {
        if (previous == null) SCOPE.remove();
        else SCOPE.set(previous);
    }

    public static String filterWrite(String text) {
        if (!enabled || text == null) return text;
        Scope scope = SCOPE.get();
        if (scope != null && !scope.restrict) return text;
        if (scope != null && SdlSessionControl.rawKeyboard() && nativeTextWrite()) {
            // lwjgl3ify replaces vanilla's typed text with its SDL buffer.
            // With SDL text input stopped, use the original keyboard character instead.
            return rawText(scope.character);
        }
        if (text.chars().allMatch(c -> c < 128)) return text;
        if (scope == null && !nativeTextWrite()) return text;
        StringBuilder ascii = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 128) ascii.append(c);
        }
        if (!reported) {
            reported = true;
            System.out.println("[WhiteChat] Restricted non-ASCII keyboard text at GuiTextField.");
        }
        return ascii.toString();
    }

    public static boolean skipWrite(String original, String filtered) {
        if (original == null || filtered == null || !filtered.isEmpty()) return false;
        if (!original.isEmpty()) return true;
        Scope scope = SCOPE.get();
        return enabled && SdlSessionControl.rawKeyboard() && scope != null
            && scope.restrict && nativeTextWrite();
    }

    static String rawText(char character) {
        return character >= 32 && character <= 126 ? String.valueOf(character) : "";
    }

    private static boolean nativeTextWrite() {
        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
            if (frame.getMethodName().contains("lwjgl3ify$denyStandardTextInput")) return true;
        }
        return false;
    }
}
