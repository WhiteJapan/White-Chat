package dev.whitejpn.wechat;

import java.awt.Color;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class WhiteChatScreen {
    public interface Host {
        void whitechat$attach(WhiteChatScreen settings);
    }

    private static final int TEXT = 0xfff5f5f5;
    private static final int MUTED = 0xffb7b7b7;
    private static final int PANEL = 0xf0161616;
    private static final int SURFACE = 0xff242424;
    private static final int BORDER = 0xff505050;
    private static final int INK = 0xff141414;
    private static final int[] DEFAULT_COLORS = {
            WhiteChatSettings.BACKGROUND, WhiteChatSettings.SELECTION, WhiteChatSettings.ACCENT,
            WhiteChatSettings.CANDIDATE_TEXT, WhiteChatSettings.SELECTED_TEXT
    };
    private static final String[] CANDIDATES = {"//set", "//sel", "//searchitem"};
    private static final String[] COLOR_NAMES_JA = {
            "候補一覧の背景", "選択行の背景", "選択行の左端", "通常の文字色", "選択中の文字色"
    };
    private static final String[] COLOR_NAMES_EN = {
            "List background", "Selected row", "Selection accent", "Candidate text", "Selected text"
    };
    private static final int STRIPS = 32;

    private final Object screen;
    private final Object parent;
    private final boolean japanese;
    private final Field width;
    private final Field height;
    private final Field font;
    private final Method background;
    private final Method rectangle;
    private final Method gradient;
    private final Method shadowText;
    private final Method trimText;
    private final Method textWidth;
    private final Constructor<?> inputConstructor;
    private final Method inputText, setInputText, inputKey, inputClick, inputDraw, inputFocus, inputLimit;
    private final int[] colors;
    private final String[] hex = new String[DEFAULT_COLORS.length];
    private final float[] hsv = new float[3];
    private boolean commandsOnly;
    private enum Tab { APPEARANCE, HISTORY, EMOJI, INPUT, NOTIFICATIONS }

    private Tab activeTab = Tab.APPEARANCE;
    private boolean windowsEmoji;
    private boolean emojiCompletion;
    private ImeProvider imeProvider;
    private boolean updateNotifications;
    private int selected;
    private int originalColor;
    private boolean pickerOpen;
    private int drag;
    private Object renderer;
    private Object colorInput;
    private Box inputBounds;
    private boolean invalidCode;
    private boolean scalingUnavailable;

    WhiteChatScreen(Object screen, Object parent, boolean japanese) throws ReflectiveOperationException {
        this.screen = screen;
        this.parent = parent;
        this.japanese = japanese;
        Class<?> type = screen.getClass();
        width = ChatBridge.field(type, "field_146294_l");
        height = ChatBridge.field(type, "field_146295_m");
        font = ChatBridge.field(type, "field_146289_q");
        background = ChatBridge.method(type, "func_146276_q_");
        rectangle = ChatBridge.method(type, "func_73734_a", int.class, int.class, int.class, int.class, int.class);
        gradient = ChatBridge.method(type, "func_73733_a",
                int.class, int.class, int.class, int.class, int.class, int.class);
        shadowText = ChatBridge.method(font.getType(), "func_78276_b", String.class, int.class, int.class, int.class);
        trimText = ChatBridge.method(font.getType(), "func_78269_a", String.class, int.class);
        textWidth = ChatBridge.method(font.getType(), "func_78256_a", String.class);
        Class<?> input = Class.forName("net.minecraft.client.gui.GuiTextField");
        inputConstructor = input.getConstructor(font.getType(), int.class, int.class, int.class, int.class);
        inputText = ChatBridge.method(input, "func_146179_b");
        setInputText = ChatBridge.method(input, "func_146180_a", String.class);
        inputKey = ChatBridge.method(input, "func_146201_a", char.class, int.class);
        inputClick = ChatBridge.method(input, "func_146192_a", int.class, int.class, int.class);
        inputDraw = ChatBridge.method(input, "func_146194_f");
        inputFocus = ChatBridge.method(input, "func_146195_b", boolean.class);
        inputLimit = ChatBridge.method(input, "func_146203_f", int.class);
        WhiteChatSettings.load();
        colors = new int[]{WhiteChatSettings.background(), WhiteChatSettings.selection(), WhiteChatSettings.accent(),
                WhiteChatSettings.candidateText(), WhiteChatSettings.selectedText()};
        commandsOnly = WhiteChatSettings.commandsOnly();
        windowsEmoji = WhiteChatSettings.windowsEmoji();
        emojiCompletion = WhiteChatSettings.emojiCompletion();
        imeProvider = WhiteChatSettings.imeProvider();
        updateNotifications = WhiteChatSettings.updateNotifications();
        updateHex();
        select(0);
    }

    public void draw(int mouseX, int mouseY) {
        ChatBridge.call(background, screen);
        renderer = ChatBridge.read(font, screen);
        Layout layout = layout();
        if (layout.scale == 1f) {
            drawSettings(layout, mouseX, mouseY);
            return;
        }
        GuiMatrix matrix = GuiMatrix.INSTANCE;
        try {
            if (matrix == null) {
                throw new IllegalStateException("No compatible GUI matrix API was found");
            }
            matrix.pushScale(layout.scale);
        } catch (RuntimeException | LinkageError error) {
            scalingUnavailable = true;
            Logger.getLogger("WhiteChat").log(Level.WARNING, "Settings UI scaling is unavailable", error);
            drawSettings(layout(), mouseX, mouseY);
            return;
        }
        try {
            drawSettings(layout, layout.unscale(mouseX), layout.unscale(mouseY));
        } finally {
            ChatBridge.call(matrix.pop, null);
        }
    }

    private void drawSettings(Layout layout, int mouseX, int mouseY) {
        frame(layout.panel, PANEL, BORDER);
        label("WhiteChat", layout.panel.x + 12, layout.panel.y + 11, layout.panel.w - 24, TEXT);
        tab(layout.tab(Tab.APPEARANCE), tr("外観", "Appearance"), activeTab == Tab.APPEARANCE, mouseX, mouseY);
        tab(layout.tab(Tab.HISTORY), tr("履歴", "History"), activeTab == Tab.HISTORY, mouseX, mouseY);
        tab(layout.tab(Tab.EMOJI), tr("絵文字", "Emoji"), activeTab == Tab.EMOJI, mouseX, mouseY);
        tab(layout.tab(Tab.INPUT), tr("日本語入力", "Input"), activeTab == Tab.INPUT, mouseX, mouseY);
        tab(layout.tab(Tab.NOTIFICATIONS), tr("\u901a\u77e5", "Notices"), activeTab == Tab.NOTIFICATIONS, mouseX, mouseY);
        switch (activeTab) {
            case NOTIFICATIONS: drawNotifications(layout, mouseX, mouseY); break;
            case INPUT: drawInput(layout, mouseX, mouseY); break;
            case HISTORY: drawHistory(layout, mouseX, mouseY); break;
            case EMOJI: drawEmoji(layout, mouseX, mouseY); break;
            default: drawAppearance(layout, mouseX, mouseY);
        }
        button(layout.cancel, tr("キャンセル", "Cancel"), false, mouseX, mouseY);
        button(layout.done, tr("保存して閉じる", "Save & close"), true, mouseX, mouseY);
        if (pickerOpen) {
            drawPicker(layout, mouseX, mouseY);
        }
    }

    private void drawNotifications(Layout layout, int x, int y) {
        section(layout.section, tr("\u30ea\u30ea\u30fc\u30b9\u901a\u77e5", "Release notifications"));
        button(layout.emoji, updateNotifications
                ? tr("\u66f4\u65b0\u901a\u77e5: \u30aa\u30f3", "Update notices: On")
                : tr("\u66f4\u65b0\u901a\u77e5: \u30aa\u30d5", "Update notices: Off"), false, x, y);
        label(tr("GitHub \u306e\u6b63\u5f0f\u30ea\u30ea\u30fc\u30b9\u3092\u78ba\u8a8d\u3057\u307e\u3059", "Checks public GitHub releases."),
                layout.section.x, layout.emoji.y + 30, layout.section.w, MUTED);
        label(tr("\u73fe\u5728\u306e\u30d0\u30fc\u30b8\u30e7\u30f3: ", "Installed version: ") + UpdateNotifier.version(),
                layout.section.x, layout.emoji.y + 43, layout.section.w, TEXT);
    }

    private void drawAppearance(Layout layout, int mouseX, int mouseY) {
        section(layout.section, tr("コマンド補完の配色", "Command suggestion colors"));
        for (int index = 0; index < colors.length; index++) {
            Box row = layout.row(index);
            fill(row, rowColor(row.has(mouseX, mouseY)));
            swatch(new Box(row.x + row.w - 27, row.y + 4, 15, 13), colors[index]);
            label(colorName(index), row.x + 8, row.y + 7, row.w - 41, TEXT);
            label(">", row.x + row.w - 9, row.y + 7, 7, MUTED);
        }
        drawPreview(layout.preview);
        button(layout.reset, tr("初期色に戻す", "Reset colors"), false, mouseX, mouseY);
    }

    private ImeProvider[] inputChoices() {
        java.util.List<ImeProvider> options = new java.util.ArrayList<>();
        for (ImeProvider provider : ImeProvider.values()) {
            if (provider.available(TomImeCompat.available(), SdlImeCompat.available())) options.add(provider);
        }
        return options.toArray(new ImeProvider[0]);
    }

    private void drawInput(Layout layout, int x, int y) {
        section(layout.section, tr("日本語入力の提供元", "Japanese input provider"));
        ImeProvider[] options = inputChoices();
        for (int i = 0; i < options.length; i++) {
            ImeProvider provider = options[i];
            String name = provider == ImeProvider.WHITECHAT ? "WhiteChat"
                    : provider == ImeProvider.TOM ? "TrainOperationManage (TOM)"
                    : provider == ImeProvider.LWJGL3IFY ? "lwjgl3ify"
                    : tr("日本語入力を無効化", "Disable Japanese input");
            button(layout.inputOption(i), name, imeProvider == provider, x, y);
        }
        if (imeProvider == ImeProvider.TOM) {
            label(tr("TOM の設定有効化に再起動が必要な場合があります", "TOM may need a restart after enabling."),
                    layout.section.x, layout.section.y + 108, layout.section.w, MUTED);
            if (SdlImeCompat.available()) label(tr("lwjgl3ify 併用は試験段階です", "TOM + lwjgl3ify: experimental."),
                    layout.section.x, layout.section.y + 119, layout.section.w, MUTED);
        } else if (imeProvider == ImeProvider.WHITECHAT && SdlImeCompat.available()) {
            label(tr("WhiteChat \u72ec\u81ea Windows IME / SDL \u306e IME \u306f\u505c\u6b62", "WhiteChat native Windows IME; SDL IME off."),
                    layout.section.x, layout.section.y + 108, layout.section.w, MUTED);
        } else if (imeProvider.suppressSdl() && SdlImeCompat.failed()) {
            label(tr("SDL の停止に失敗しました", "SDL session control failed."),
                    layout.section.x, layout.section.y + 108, layout.section.w, MUTED);
        }
    }

    private void drawEmoji(Layout layout, int mouseX, int mouseY) {
        section(layout.section, tr("絵文字の表示と入力", "Emoji display and input"));
        if (WindowsEmoji.installed() != null || windowsEmoji) {
            button(layout.emoji, windowsEmoji ? tr("Windows 標準", "Windows default") : "Twemoji",
                    false, mouseX, mouseY);
        } else {
            label("Twemoji", layout.emoji.x, layout.emoji.y + 5, layout.emoji.w, TEXT);
        }
        button(layout.emojiCompletion, emojiCompletion
                ? tr("絵文字の予測変換: オン", "Emoji suggestions: On")
                : tr("絵文字の予測変換: オフ", "Emoji suggestions: Off"), false, mouseX, mouseY);
    }

    private void drawPicker(Layout layout, int mouseX, int mouseY) {
        fill(layout.shade, 0xb0000000);
        frame(layout.editor, 0xff181818, 0xff777777);
        section(layout.pickerTitle, colorName(selected));
        Box square = layout.square;
        for (int index = 0; index < STRIPS; index++) {
            fill(strip(square, index), Color.HSBtoRGB(hsv[0], index / (STRIPS - 1f), 1f));
            fill(strip(layout.hue, index), Color.HSBtoRGB(index / (float) STRIPS, 1f, 1f));
        }
        ChatBridge.call(gradient, screen, square.x, square.y, square.x + square.w, square.y + square.h,
                0x00000000, 0xff000000);
        marker(square.x + Math.round(hsv[1] * (square.w - 1)),
                square.y + Math.round((1f - hsv[2]) * (square.h - 1)));
        barMarker(layout.hue, hsv[0]);
        int alpha = colors[selected] >>> 24;
        label(tr("不透明度 ", "Opacity ") + Math.round(alpha * 100f / 255f) + "%",
                layout.alpha.x, layout.alpha.y - 10, layout.alpha.w, MUTED);
        checker(layout.alpha);
        for (int index = 0; index < STRIPS; index++) {
            int opacity = index * 255 / (STRIPS - 1);
            fill(strip(layout.alpha, index), (opacity << 24) | (colors[selected] & 0xffffff));
        }
        barMarker(layout.alpha, alpha / 255f);
        ensureInput(layout.code);
        label(tr("カラーコード", "Hex color"), layout.code.x, layout.code.y - 10, layout.code.w, MUTED);
        ChatBridge.call(inputDraw, colorInput);
        if (invalidCode) {
            fill(new Box(layout.code.x, layout.code.y + layout.code.h - 1, layout.code.w, 1), 0xffff7575);
        }
        label("#RRGGBB / #AARRGGBB", layout.code.x, layout.code.y + layout.code.h + 4, layout.code.w,
                invalidCode ? 0xffff9292 : MUTED);
        drawPreview(layout.pickerPreview);
        button(layout.pickerCancel, tr("戻す", "Cancel"), false, mouseX, mouseY);
        button(layout.pickerDone, tr("決定", "Done"), !invalidCode, mouseX, mouseY);
    }

    private void drawPreview(Box preview) {
        label(tr("プレビュー", "Preview"), preview.x, preview.y - 11, preview.w, MUTED);
        checker(preview, 8);
        fill(new Box(preview.x + 4, preview.y + 4, preview.w - 8, 28), colors[0]);
        fill(new Box(preview.x + 5, preview.y + 5, preview.w - 10, 9), colors[1]);
        fill(new Box(preview.x + 5, preview.y + 5, 2, 9), colors[2]);
        for (int index = 0; index < CANDIDATES.length; index++) {
            int color = index == 0 ? colors[4] : colors[3];
            if (WhiteChatSettings.isTextVisible(color)) {
                label(CANDIDATES[index], preview.x + 10, preview.y + 5 + index * 9, preview.w - 20, color);
            }
        }
        fill(new Box(preview.x + 4, preview.y + 33, preview.w - 8, 11), INK);
        label("//se_", preview.x + 8, preview.y + 34, preview.w - 16, TEXT);
    }

    private void drawHistory(Layout layout, int mouseX, int mouseY) {
        section(layout.section, tr("送信履歴", "Sent history"));
        Box toggle = layout.historyToggle;
        fill(toggle, rowColor(toggle.has(mouseX, mouseY)));
        label(tr("コマンドだけ呼び戻す", "Recall commands only"), toggle.x + 5, toggle.y + 6, toggle.w - 40, TEXT);
        Box check = new Box(toggle.x + toggle.w - 20, toggle.y + 5, 11, 11);
        frame(check, INK, commandsOnly ? TEXT : MUTED);
        if (commandsOnly) {
            fill(new Box(check.x + 3, check.y + 3, 5, 5), TEXT);
        }
        label(tr("↑ / ↓ で / と // の履歴だけをたどります", "Up / Down will skip regular chat messages."),
                toggle.x + 2, toggle.y + 31, toggle.w, MUTED);
    }

    public void click(int x, int y) {
        Layout layout = layout();
        x = layout.unscale(x);
        y = layout.unscale(y);
        drag = 0;
        if (pickerOpen) {
            ensureInput(layout.code);
            ChatBridge.call(inputClick, colorInput, x, y, 0);
            if (layout.code.has(x, y)) {
                return;
            }
            if (layout.pickerCancel.has(x, y)) {
                finishPicker(false);
            } else if (layout.pickerDone.has(x, y)) {
                if (!invalidCode) finishPicker(true);
            } else {
                if (layout.square.has(x, y)) drag = 1;
                else if (layout.hue.has(x, y)) drag = 2;
                else if (layout.alpha.has(x, y)) drag = 3;
                drag(layout, x, y);
            }
        } else if (layout.done.has(x, y)) {
            if (dirty()) {
                WhiteChatSettings.save(colors[0], colors[1], colors[2], colors[3], colors[4], commandsOnly, windowsEmoji, emojiCompletion, imeProvider, updateNotifications);
            }
            close();
        } else if (layout.cancel.has(x, y)) {
            close();
        } else if (layout.tab(Tab.APPEARANCE).has(x, y)) {
            activeTab = Tab.APPEARANCE;
        } else if (layout.tab(Tab.HISTORY).has(x, y)) {
            activeTab = Tab.HISTORY;
        } else if (layout.tab(Tab.EMOJI).has(x, y)) {
            activeTab = Tab.EMOJI;
        } else if (layout.tab(Tab.INPUT).has(x, y)) {
            activeTab = Tab.INPUT;
        } else if (layout.tab(Tab.NOTIFICATIONS).has(x, y)) {
            activeTab = Tab.NOTIFICATIONS;
        } else if (activeTab == Tab.NOTIFICATIONS) {
            if (layout.emoji.has(x, y)) updateNotifications = !updateNotifications;
        } else if (activeTab == Tab.INPUT) {
            ImeProvider[] options = inputChoices();
            for (int i = 0; i < options.length; i++) {
                if (layout.inputOption(i).has(x, y)) imeProvider = options[i];
            }
        } else if (activeTab == Tab.HISTORY) {
            if (layout.historyToggle.has(x, y)) commandsOnly = !commandsOnly;
        } else if (activeTab == Tab.EMOJI) {
            if (layout.emojiCompletion.has(x, y)) emojiCompletion = !emojiCompletion;
            if (layout.emoji.has(x, y) && (WindowsEmoji.installed() != null || windowsEmoji)) {
                windowsEmoji = !windowsEmoji;
            }
        } else if (layout.reset.has(x, y)) {
            System.arraycopy(DEFAULT_COLORS, 0, colors, 0, colors.length);
            updateHex();
            select(selected);
        } else {
            for (int index = 0; index < colors.length; index++) {
                if (layout.row(index).has(x, y)) {
                    select(index);
                    originalColor = colors[index];
                    pickerOpen = true;
                    return;
                }
            }
        }
    }

    public void drag(int x, int y) {
        Layout layout = layout();
        drag(layout, layout.unscale(x), layout.unscale(y));
    }

    private void drag(Layout layout, int x, int y) {
        if (!pickerOpen || drag == 0) {
            return;
        }
        int alpha = colors[selected] >>> 24;
        if (drag == 1) {
            hsv[1] = fraction(x - layout.square.x, layout.square.w);
            hsv[2] = 1f - fraction(y - layout.square.y, layout.square.h);
        } else if (drag == 2) {
            hsv[0] = fraction(x - layout.hue.x, layout.hue.w);
        } else {
            alpha = Math.round(fraction(x - layout.alpha.x, layout.alpha.w) * 255f);
        }
        colors[selected] = (alpha << 24) | (Color.HSBtoRGB(hsv[0], hsv[1], hsv[2]) & 0xffffff);
        hex[selected] = WhiteChatSettings.hex(colors[selected]);
        updateInput();
    }

    public boolean key(char value, int key) {
        if (key == 1) {
            if (pickerOpen) finishPicker(false);
            else close();
            return true;
        }
        if (!pickerOpen) {
            return false;
        }
        if (key == 28 || key == 156) {
            if (!invalidCode) finishPicker(true);
            return true;
        }
        if (colorInput == null || !(Boolean) ChatBridge.call(inputKey, colorInput, value, key)) {
            return false;
        }
        String code = ((String) ChatBridge.call(inputText, colorInput)).trim();
        invalidCode = !WhiteChatSettings.isColor(code);
        if (!invalidCode) {
            colors[selected] = WhiteChatSettings.parseColor(code, colors[selected]);
            hex[selected] = WhiteChatSettings.hex(colors[selected]);
            updatePicker();
        }
        return true;
    }

    private void finishPicker(boolean keep) {
        if (!keep) {
            colors[selected] = originalColor;
            hex[selected] = WhiteChatSettings.hex(originalColor);
        }
        if (colorInput != null) ChatBridge.call(inputFocus, colorInput, false);
        updateInput();
        pickerOpen = false;
        drag = 0;
    }

    public void close() {
        try {
            OptionsBridge.show(screen, parent);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not return to Minecraft settings", error);
        }
    }

    private void select(int index) {
        selected = index;
        updatePicker();
        updateInput();
    }

    private void updatePicker() {
        int color = colors[selected];
        Color.RGBtoHSB((color >> 16) & 255, (color >> 8) & 255, color & 255, hsv);
    }

    private void ensureInput(Box box) {
        if (inputBounds != null && inputBounds.x == box.x && inputBounds.y == box.y && inputBounds.w == box.w) {
            return;
        }
        try {
            String draft = colorInput == null ? hex[selected] : (String) ChatBridge.call(inputText, colorInput);
            colorInput = inputConstructor.newInstance(ChatBridge.read(font, screen), box.x, box.y, box.w, box.h);
            ChatBridge.call(inputLimit, colorInput, 9);
            ChatBridge.call(setInputText, colorInput, draft);
            inputBounds = box;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Could not create the WhiteChat color field", error);
        }
    }

    private void updateInput() {
        invalidCode = false;
        if (colorInput != null) {
            ChatBridge.call(setInputText, colorInput, hex[selected]);
        }
    }

    private boolean dirty() {
        return colors[0] != WhiteChatSettings.background() || colors[1] != WhiteChatSettings.selection()
                || colors[2] != WhiteChatSettings.accent() || colors[3] != WhiteChatSettings.candidateText()
                || colors[4] != WhiteChatSettings.selectedText() || commandsOnly != WhiteChatSettings.commandsOnly()
                || windowsEmoji != WhiteChatSettings.windowsEmoji()
                || emojiCompletion != WhiteChatSettings.emojiCompletion()
                || imeProvider != WhiteChatSettings.imeProvider()
                || updateNotifications != WhiteChatSettings.updateNotifications();
    }

    private void updateHex() {
        for (int index = 0; index < colors.length; index++) {
            hex[index] = WhiteChatSettings.hex(colors[index]);
        }
    }

    private Layout layout() {
        return new Layout((Integer) ChatBridge.read(width, screen), (Integer) ChatBridge.read(height, screen),
                scalingUnavailable);
    }

    private String tr(String ja, String en) {
        return japanese ? ja : en;
    }

    private String colorName(int index) {
        return (japanese ? COLOR_NAMES_JA : COLOR_NAMES_EN)[index];
    }

    private void button(Box bounds, String text, boolean active, int x, int y) {
        boolean hover = bounds.has(x, y);
        frame(bounds, active ? (hover ? 0xffdddddd : TEXT) : rowColor(hover), active ? TEXT : BORDER);
        int textSize = (Integer) ChatBridge.call(textWidth, renderer, text);
        int inset = Math.max(3, (bounds.w - textSize) / 2);
        label(text, bounds.x + inset, bounds.y + (bounds.h - 8) / 2, bounds.w - inset - 2, active ? INK : TEXT);
    }

    private void tab(Box bounds, String text, boolean active, int x, int y) {
        fill(bounds, rowColor(bounds.has(x, y)));
        if (active) {
            fill(new Box(bounds.x, bounds.y + bounds.h - 2, bounds.w, 2), TEXT);
        }
        label(text, bounds.x + 8, bounds.y + 5, bounds.w - 15, active ? TEXT : MUTED);
    }

    private void section(Box box, String title) {
        label(title, box.x, box.y + 3, box.w, TEXT);
    }

    private static int rowColor(boolean hover) {
        return hover ? 0xff363636 : SURFACE;
    }

    private void label(String text, int x, int y, int maxWidth, int color) {
        if (maxWidth <= 0) return;
        String visible = (String) ChatBridge.call(trimText, renderer, text, maxWidth);
        ChatBridge.call(shadowText, renderer, visible, x, y, color);
    }

    private void frame(Box bounds, int color, int border) {
        fill(bounds, border);
        fill(new Box(bounds.x + 1, bounds.y + 1, bounds.w - 2, bounds.h - 2), color);
    }

    private void fill(Box box, int color) {
        if (box.w > 0 && box.h > 0) {
            ChatBridge.call(rectangle, null, box.x, box.y, box.x + box.w, box.y + box.h, color);
        }
    }

    private void checker(Box box) {
        checker(box, 4);
    }

    private void checker(Box box, int size) {
        for (int y = 0; y < box.h; y += size) {
            for (int x = 0; x < box.w; x += size) {
                fill(new Box(box.x + x, box.y + y, Math.min(size, box.w - x), Math.min(size, box.h - y)),
                        ((x + y) / size % 2 == 0) ? 0xff545454 : 0xff333333);
            }
        }
    }

    private void swatch(Box box, int color) {
        fill(box, 0xff909090);
        Box inner = new Box(box.x + 1, box.y + 1, box.w - 2, box.h - 2);
        checker(inner);
        fill(inner, color);
    }

    private void marker(int x, int y) {
        Box bounds = new Box(x - 3, y - 3, 7, 7);
        fill(bounds, 0xff121412);
        fill(new Box(x - 2, y - 2, 5, 5), 0xffeeeeee);
        fill(new Box(x - 1, y - 1, 3, 3), 0xff121412);
    }

    private void barMarker(Box box, float value) {
        int x = box.x + Math.round(value * (box.w - 1));
        frame(new Box(x - 2, box.y - 1, 5, box.h + 2), 0x00000000, 0xff171a17);
        fill(new Box(x, box.y - 1, 1, box.h + 2), 0xffffffff);
    }

    private static float fraction(int position, int length) {
        return Math.max(0f, Math.min(1f, position / Math.max(1f, length - 1f)));
    }

    private static Box strip(Box bounds, int index) {
        int left = bounds.w * index / STRIPS;
        int right = bounds.w * (index + 1) / STRIPS;
        return new Box(bounds.x + left, bounds.y, right - left, bounds.h);
    }

    private static final class Box {
        final int x, y, w, h;

        Box(int x, int y, int w, int h) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean has(int mouseX, int mouseY) {
            return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        }
    }

    private static final class GuiMatrix {
        static final GuiMatrix INSTANCE = resolve();

        private final Method push;
        private final Method pop;
        private final Method scale;

        private GuiMatrix(Class<?> type) throws NoSuchMethodException {
            push = type.getMethod("glPushMatrix");
            pop = type.getMethod("glPopMatrix");
            scale = type.getMethod("glScalef", float.class, float.class, float.class);
        }

        private static GuiMatrix resolve() {
            // Reflective GL11 calls bypass Angelica's bytecode redirects.
            for (String owner : new String[]{
                    "com.gtnewhorizons.angelica.glsm.GLSMMatrices",
                    "com.gtnewhorizons.angelica.glsm.GLStateManager",
                    "org.lwjglx.opengl.GL11",
                    "org.lwjgl.opengl.GL11"}) {
                try {
                    Class<?> type = Class.forName(owner, false, WhiteChatScreen.class.getClassLoader());
                    return new GuiMatrix(type);
                } catch (ReflectiveOperationException | LinkageError ignored) {
                    // Try another renderer if the matrix API is unavailable.
                }
            }
            return null;
        }

        void pushScale(float factor) {
            ChatBridge.call(push, null);
            try {
                ChatBridge.call(scale, null, factor, factor, 1f);
            } catch (RuntimeException | LinkageError failure) {
                ChatBridge.call(pop, null);
                throw failure;
            }
        }
    }

    private static final class Layout {
        private static final int PANEL_WIDTH = 440;
        private static final int PANEL_HEIGHT = 213;
        private static final int VIEWPORT_MARGIN = 20;
        private static final float TARGET_SCALE = 1.25f;

        final float scale;
        final Box panel, section, preview, reset, cancel, done, historyToggle, emoji, emojiCompletion, sdlToggle;
        final Box shade, editor, pickerTitle, square, hue, alpha, code, pickerPreview, pickerCancel, pickerDone;

        Box inputOption(int index) {
            return new Box(section.x, section.y + 17 + index * 22, section.w, 20);
        }

        Layout(int screenWidth, int screenHeight, boolean scalingUnavailable) {
            scale = scalingUnavailable ? 1f : Math.max(1f, Math.min(TARGET_SCALE,
                    Math.min(screenWidth / (float) (PANEL_WIDTH + VIEWPORT_MARGIN),
                            screenHeight / (float) (PANEL_HEIGHT + VIEWPORT_MARGIN))));
            int width = unscale(screenWidth);
            int height = unscale(screenHeight);
            int panelWidth = Math.min(PANEL_WIDTH, width - VIEWPORT_MARGIN);
            int left = (width - panelWidth) / 2;
            int top = (height - PANEL_HEIGHT) / 2;
            int contentWidth = panelWidth - 24;
            int rowWidth = contentWidth * 54 / 100;
            panel = new Box(left, top, panelWidth, PANEL_HEIGHT);
            section = new Box(left + 12, top + 49, contentWidth, 15);
            historyToggle = new Box(section.x, top + 66, contentWidth, 23);
            preview = new Box(section.x + rowWidth + 12, top + 78, contentWidth - rowWidth - 12, 48);
            emoji = new Box(section.x, top + 66, contentWidth, 23);
            emojiCompletion = new Box(section.x, top + 93, contentWidth, 23);
            sdlToggle = new Box(section.x, top + 120, contentWidth, 23);
            reset = new Box(section.x, top + 179, 83, 21);
            done = new Box(left + panelWidth - 103, top + 179, 91, 21);
            cancel = new Box(done.x - 73, done.y, 67, 21);

            shade = new Box(0, 0, (int) Math.ceil(screenWidth / scale), (int) Math.ceil(screenHeight / scale));
            int editorWidth = Math.min(330, panelWidth - 12);
            editor = new Box((width - editorWidth) / 2, (height - 162) / 2, editorWidth, 162);
            pickerTitle = new Box(editor.x + 12, editor.y + 9, editor.w - 24, 14);
            int columnWidth = (editor.w - 36) / 2;
            int pickerX = editor.x + 12;
            int rightX = pickerX + columnWidth + 12;
            square = new Box(pickerX, editor.y + 29, columnWidth, 61);
            hue = new Box(pickerX, editor.y + 96, columnWidth, 8);
            alpha = new Box(pickerX, editor.y + 123, columnWidth, 8);
            code = new Box(rightX, editor.y + 43, columnWidth, 17);
            pickerPreview = new Box(rightX, editor.y + 90, columnWidth, 48);
            pickerDone = new Box(editor.x + editor.w - 58, editor.y + 138, 46, 16);
            pickerCancel = new Box(pickerDone.x - 54, pickerDone.y, 48, 16);
        }

        int unscale(int coordinate) {
            return (int) Math.floor(coordinate / scale);
        }

        Box tab(Tab tab) {
            int width = Math.min(76, (panel.w - 24 - 4 * (Tab.values().length - 1)) / Tab.values().length);
            return new Box(panel.x + 12 + tab.ordinal() * (width + 4), panel.y + 26, width, 18);
        }

        Box row(int index) {
            return new Box(section.x, section.y + 17 + index * 22, section.w * 54 / 100, 20);
        }
    }
}
