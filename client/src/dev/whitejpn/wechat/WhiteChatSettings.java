package dev.whitejpn.wechat;

import net.minecraftforge.common.config.Configuration;
import net.minecraftforge.common.config.Property;

import java.io.File;
import java.util.Locale;
import java.util.regex.Pattern;

public final class WhiteChatSettings {
    private static final Pattern HEX_COLOR = Pattern.compile("#?(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})");
    static final int BACKGROUND = 0xee17232b;
    static final int SELECTION = 0xff315a65;
    static final int ACCENT = 0xff80e3d0;
    static final int CANDIDATE_TEXT = 0xffc3d3dc;
    static final int SELECTED_TEXT = 0xffffffff;
    private static File gameDirectory = new File(".");
    private static int background = BACKGROUND;
    private static int selection = SELECTION;
    private static int accent = ACCENT;
    private static int candidateText = CANDIDATE_TEXT;
    private static int selectedText = SELECTED_TEXT;
    private static boolean commandsOnly;
    private static boolean windowsEmoji;
    private static boolean emojiCompletion = true;
    private static boolean loaded;
    private static boolean updateNotifications = true;
    static boolean updateNotifications() { return updateNotifications; }
    private static ImeProvider imeProvider = ImeProvider.WHITECHAT;

    static ImeProvider imeProvider() { return imeProvider; }

    private static final class Loaded {
        static final Configuration CONFIG = new Configuration(new File(gameDirectory, "config/WhiteChat.cfg"));
        static final Property PANEL_COLOR = color("background", "#EE17232B");
        static final Property SELECTION_COLOR = color("selection", "#FF315A65");
        static final Property ACCENT_COLOR = color("selectionAccent", "#FF80E3D0");
        static final Property CANDIDATE_TEXT_COLOR = color("candidateText", hex(CANDIDATE_TEXT));
        static final Property SELECTED_TEXT_COLOR = color("selectedText", hex(SELECTED_TEXT));
        static final Property EMOJI_COMPLETION = CONFIG.get("appearance", "emojiCompletion", true,
                "Show emoji suggestions while typing a shortcode in chat.");
        static final Property WINDOWS_EMOJI = CONFIG.get("appearance", "windowsEmoji", false,
                "Use the installed Segoe UI Emoji color glyphs when available.");
        static final Property UPDATES = CONFIG.get("notifications", "updateNotifications", true,
                "Check the public WhiteChat GitHub release once per hour while playing.");
        static final Property PROVIDER = CONFIG.get("input", "imeProvider", "",
                "Choose WHITECHAT, TOM, LWJGL3IFY or NONE. Empty migrates the previous switches.");
        static final Property IME = CONFIG.get("input", "whiteChatIme", true,
                "Enable WhiteChat Japanese input.");
        static final Property TOM = TomImeCompat.available() ? CONFIG.get("input", "disableTomIme", true,
                "Suppress TrainOperationManage Japanese input while WhiteChat is installed.") : null;
        static final Property SDL = SdlImeCompat.available() ? CONFIG.get("input", "disableLwjgl3ifyIme", false,
                "Stop lwjgl3ify native SDL IME sessions and use raw ASCII keyboard input.") : null;
        static final Property HISTORY = CONFIG.get("history", "commandsOnly", false,
                "Skip ordinary chat when browsing sent history with the arrow keys.");
    }

    private WhiteChatSettings() {
    }

    static void setGameDirectory(File directory) {
        gameDirectory = directory;
    }

    public static int background() {
        return background;
    }

    public static int selection() {
        return selection;
    }

    public static int accent() {
        return accent;
    }

    static int candidateText() {
        return candidateText;
    }

    static int selectedText() {
        return selectedText;
    }

    public static boolean commandsOnly() {
        return commandsOnly;
    }

    static boolean emojiCompletion() {
        return emojiCompletion;
    }

    static boolean windowsEmoji() {
        load();
        return windowsEmoji;
    }

    public static void load() {
        if (!loaded) {
            readValues();
        }
    }

    static void save(int background, int selection, int accent, int candidateText, int selectedText,
                     boolean commandsOnly, boolean windowsEmoji, boolean emojiCompletion,
                     ImeProvider provider, boolean updateNotifications) {
        Loaded.PANEL_COLOR.set(hex(background));
        Loaded.SELECTION_COLOR.set(hex(selection));
        Loaded.ACCENT_COLOR.set(hex(accent));
        Loaded.CANDIDATE_TEXT_COLOR.set(hex(candidateText));
        Loaded.SELECTED_TEXT_COLOR.set(hex(selectedText));
        Loaded.HISTORY.set(commandsOnly);
        Loaded.UPDATES.set(updateNotifications);
        Loaded.WINDOWS_EMOJI.set(windowsEmoji);
        Loaded.PROVIDER.set(provider.name());
        Loaded.IME.set(provider.whiteChat());
        if (Loaded.TOM != null) Loaded.TOM.set(provider.suppressTom());
        if (Loaded.SDL != null) Loaded.SDL.set(provider.suppressSdl());
        if (provider == ImeProvider.TOM) TomImeCompat.enableOwnSetting();
        Loaded.EMOJI_COMPLETION.set(emojiCompletion);
        readValues();
        if (Loaded.CONFIG.hasChanged()) {
            Loaded.CONFIG.save();
        }
    }

    static String hex(int color) {
        return String.format(Locale.ROOT, "#%08X", color);
    }

    private static void readValues() {
        background = parseColor(Loaded.PANEL_COLOR.getString(), BACKGROUND);
        selection = parseColor(Loaded.SELECTION_COLOR.getString(), SELECTION);
        accent = parseColor(Loaded.ACCENT_COLOR.getString(), ACCENT);
        candidateText = parseColor(Loaded.CANDIDATE_TEXT_COLOR.getString(), CANDIDATE_TEXT);
        selectedText = parseColor(Loaded.SELECTED_TEXT_COLOR.getString(), SELECTED_TEXT);
        commandsOnly = Loaded.HISTORY.getBoolean();
        updateNotifications = Loaded.UPDATES.getBoolean();
        windowsEmoji = Loaded.WINDOWS_EMOJI.getBoolean();
        emojiCompletion = Loaded.EMOJI_COMPLETION.getBoolean();
        imeProvider = ImeProvider.resolve(Loaded.PROVIDER.getString(),
                Loaded.IME.getBoolean(), Loaded.TOM == null || Loaded.TOM.getBoolean(),
                Loaded.SDL == null || Loaded.SDL.getBoolean(), TomImeCompat.available(), SdlImeCompat.available());
        // Release the previous owner before allowing the selected provider to attach.
        dev.whitejpn.chatime.ChatInput.setEnabled(false);
        TomImeCompat.suppress(true);
        SdlImeCompat.suppress(imeProvider.suppressSdl());
        TomImeCompat.suppress(imeProvider.suppressTom());
        dev.whitejpn.chatime.ChatInput.setEnabled(imeProvider.whiteChat());
        System.out.println("[WhiteChat] IME provider: " + imeProvider);
        loaded = true;
    }

    private static Property color(String name, String value) {
        return Loaded.CONFIG.get("completion", name, value, "Use #RRGGBB or #AARRGGBB (alpha first).", HEX_COLOR);
    }

    static int parseColor(String value, int fallback) {
        if (!isColor(value)) {
            return fallback;
        }
        String digits = value.startsWith("#") ? value.substring(1) : value;
        int color = (int) Long.parseLong(digits, 16);
        return digits.length() == 6 ? color | 0xff000000 : color;
    }

    static boolean isColor(String value) {
        return HEX_COLOR.matcher(value).matches();
    }

    static boolean isTextVisible(int argb) {
        // The 1.7.10 font renderer treats alpha values 0 through 3 as opaque.
        return (argb >>> 24) >= 4;
    }
}
