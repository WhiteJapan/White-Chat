package dev.whitejpn.chatime;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.logging.Level;
import java.util.logging.Logger;
import dev.whitejpn.wechat.KeyboardTextRestriction;
import dev.whitejpn.wechat.SdlWindowAccess;
import dev.whitejpn.wechat.SdlSessionControl;

public final class ChatInput {
    private static final Logger LOGGER = Logger.getLogger("JapaneseChatInput");
    private static WindowIme ime;
    private static ChatInput active;
    private static boolean enabled = true;

    public static void setEnabled(boolean value) {
        if (enabled == value) return;
        enabled = value;
        if (!enabled) {
            drawingScreen = null;
            foundTextBox = false;
            if (active != null) close(active.screen);
        }
    }
    private static boolean unavailable;
    private static Object drawingScreen;
    private static boolean foundTextBox;

    private static final ClassValue<TextBox> TEXT_BOXES = new ClassValue<TextBox>() {
        @Override
        protected TextBox computeValue(Class<?> type) {
            try {
                return new TextBox(type);
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Could not access the focused text field", failure);
            }
        }
    };

    private final Object screen;
    private final Field width;
    private final Field height;
    private final Field font;
    private final Method textWidth;
    private final Method trimText;
    private final Method drawText;
    private final Method drawRect;
    private final boolean chat;
    private final Field input;
    private final Object genericTarget;
    private final Method refresh;
    private final Field clearSearch;
    private final Field signLine;
    private final Field signText;
    private final TextBox textBox;
    private boolean attached;
    private TextPreview preview;
    private String inputMode;
    private long modeChanged;
    private boolean drawingSign;

    private ChatInput(Object screen, Object genericTarget) throws ReflectiveOperationException {
        this.screen = screen;
        this.genericTarget = genericTarget;
        Class<?> type = screen.getClass();
        width = field(type, "field_146294_l");
        height = field(type, "field_146295_m");
        font = field(type, "field_146289_q");
        textWidth = method(font.getType(), "func_78256_a", String.class);
        trimText = method(font.getType(), "func_78262_a", String.class, int.class, boolean.class);
        drawText = method(font.getType(), "func_78261_a", String.class, int.class, int.class, int.class);
        drawRect = method(Class.forName("net.minecraft.client.gui.Gui", false, type.getClassLoader()),
                "func_73734_a", int.class, int.class, int.class, int.class, int.class);

        if (genericTarget != null) {
            chat = false;
            input = null;
            refresh = null;
            clearSearch = null;
            signLine = null;
            signText = null;
            textBox = TEXT_BOXES.get(genericTarget.getClass());
            return;
        }

        Class<?> owner = type;
        while (owner != null && !isEditorScreen(owner.getName())) {
            owner = owner.getSuperclass();
        }
        if (owner == null) {
            throw new IllegalArgumentException("Missing Minecraft screen superclass");
        }
        chat = owner.getSimpleName().equals("GuiChat");

        switch (owner.getSimpleName()) {
            case "GuiChat":
                input = field(owner, "field_146415_a");
                refresh = null;
                clearSearch = null;
                break;
            case "GuiRepair":
                input = field(owner, "field_147091_w");
                refresh = method(owner, "func_147090_g");
                clearSearch = null;
                break;
            case "GuiContainerCreative":
                input = field(owner, "field_147062_A");
                refresh = method(owner, "func_147053_i");
                clearSearch = field(owner, "field_147057_D");
                break;
            case "GuiEditSign":
                input = field(owner, "field_146848_f");
                refresh = null;
                clearSearch = null;
                break;
            default:
                throw new IllegalArgumentException("Unsupported screen: " + owner.getName());
        }

        if (owner.getSimpleName().equals("GuiEditSign")) {
            signLine = field(owner, "field_146851_h");
            signText = field(input.getType(), "field_145915_a");
            textBox = null;
        } else {
            signLine = null;
            signText = null;
            textBox = new TextBox(input.getType());
        }
    }

    private static boolean isEditorScreen(String name) {
        return name.equals("net.minecraft.client.gui.GuiChat")
                || name.equals("net.minecraft.client.gui.GuiRepair")
                || name.equals("net.minecraft.client.gui.inventory.GuiEditSign")
                || name.equals("net.minecraft.client.gui.inventory.GuiContainerCreative");
    }

    public static void beginScreenDraw(Object screen) {
        if (!enabled) return;
        drawingScreen = isBuiltInEditor(screen) ? null : screen;
        foundTextBox = false;
    }

    public static void observeTextBox(Object target) {
        Object screen = drawingScreen;
        if (screen == null || foundTextBox || unavailable) {
            return;
        }
        try {
            if (!TEXT_BOXES.get(target.getClass()).isEditable(target)) {
                return;
            }
            foundTextBox = true;
            update(screen, target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            if (!unavailable) disable(failure);
        }
    }

    public static void endScreenDraw(Object screen) {
        if (!enabled) return;
        drawingScreen = null;
        if (!foundTextBox) {
            if (active != null && active.screen == screen && active.genericTarget != null) {
                close(screen);
            }
        }
    }

    public static void screenOpening() {
        if (!enabled) return;
        if (active != null) close(active.screen);
    }

    private static boolean isBuiltInEditor(Object screen) {
        for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
            if (isEditorScreen(type.getName())) {
                return true;
            }
        }
        return false;
    }

    public static void update(Object screen) {
        if (!enabled) return;
        update(screen, null);
    }

    private static void update(Object screen, Object target) {
        if (unavailable) return;
        // Never attach the native Windows provider while the SDL IME is still running.
        if (SdlWindowAccess.available() && !SdlSessionControl.rawKeyboard()) {
            if (active != null) close(active.screen);
            return;
        }
        try {
            if (active == null || active.screen != screen || active.genericTarget != target) {
                if (active != null) {
                    close(active.screen);
                }
                if (unavailable) {
                    return;
                }
                if (ime == null) {
                    ClassLoader loader = screen.getClass().getClassLoader();
                    if (loader.getResource("com/tsoft_web/IntelliInput/asm/IntelliInputCorePlugin.class") != null
                            || loader.getResource("dev/whitejpn/wechat/ScreenIme.class") != null
                            || loader.getResource("dev/whitejpn/wechat/mixin/GuiScreenImeMixin.class") != null) {
                        unavailable = true;
                        LOGGER.warning("Remove IntelliInput or update WE Chat Suggestions to 0.3.9+ to use Japanese Chat Input.");
                        return;
                    }
                    ime = new WindowIme(ChatInput::insert);
                }
                active = new ChatInput(screen, target);
            }
            active.updatePosition();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            disable(failure);
        }
    }

    private void updatePosition() throws ReflectiveOperationException {
        preview = null;
        Object target = target();
        if (!canEdit(target)) {
            if (attached) {
                attached = false;
                ime.detach();
            }
            return;
        }
        attached = ime.attach();
        if (!attached) {
            return;
        }
        ime.drainCommits();
        int guiWidth = width.getInt(screen);
        int guiHeight = height.getInt(screen);
        if (textBox == null) {
            int line = signLine.getInt(screen);
            String text = ((String[]) signText.get(target))[line];
            String composition = signComposition(text);
            int cursor = Math.min(ime.previewCursor(), composition.length());
            int cursorOffset = widthOf(text + composition.substring(0, cursor))
                    - widthOf(text + composition) / 2;
            int y = 61 + line * 9;
            ime.position(guiWidth / 2 + cursorOffset, y, y - 3, y + 11, guiWidth, guiHeight);
            return;
        }
        String text = (String) textBox.getText.invoke(target);
        int cursor = Math.min(text.length(), (Integer) textBox.getCursor.invoke(target));
        int start = Math.min(cursor, textBox.scroll.getInt(target));
        int left = textBox.x.getInt(target);
        int top = textBox.y.getInt(target);
        int padding = (Boolean) textBox.drawBackground.invoke(target) ? 4 : 0;
        int x = left + Math.min(textBox.width.getInt(target) - padding,
                padding + widthOf(text.substring(start, cursor)));
        int y = top + (padding == 0 ? 0 : (textBox.height.getInt(target) - 8) / 2);
        String composition = ime.preview();
        if (!composition.isEmpty()) {
            int selection = (Integer) textBox.getSelection.invoke(target);
            int innerWidth = Math.max(1, textBox.width.getInt(target) - padding * 2);
            preview = createPreview(text, composition, cursor, selection, start, innerWidth, left + padding, y);
            x = preview.caret;
        }
        if (chat) {
            String mode = ime.inputMode();
            if (mode != null && !mode.equals(inputMode)) {
                inputMode = mode;
                modeChanged = System.nanoTime();
            }
        }
        int rowTop = Math.min(top, y - 1);
        int rowBottom = Math.max(top + textBox.height.getInt(target), y + 9);
        ime.position(x, y, rowTop - 2, rowBottom + 2, guiWidth, guiHeight);
    }

    private TextPreview createPreview(String text, String composition, int cursor, int selection,
                                      int scroll, int innerWidth, int x, int y) throws ReflectiveOperationException {
        int start = Math.min(cursor, selection);
        int end = Math.max(cursor, selection);
        String prefix = text.substring(0, start);
        String projected = prefix + composition + text.substring(end);
        int composedEnd = start + composition.length();
        int caretIndex = start + Math.max(0, Math.min(ime.previewCursor(), composition.length()));
        int left = Math.min(start, scroll);
        String beforeCaret = projected.substring(left, caretIndex);
        if (widthOf(beforeCaret) >= innerWidth) {
            left = caretIndex - trim(beforeCaret, innerWidth - 1, true).length();
        }
        String visible = trim(projected.substring(left), innerWidth, false);
        int right = left + visible.length();
        int underlineStart = Math.min(right, Math.max(left, start));
        int underlineEnd = Math.min(right, Math.max(left, composedEnd));
        return new TextPreview(visible, x, y,
                x + widthOf(projected.substring(left, underlineStart)),
                x + widthOf(projected.substring(left, underlineEnd)),
                x + Math.min(innerWidth - 1, widthOf(projected.substring(left, caretIndex))));
    }

    private String trim(String text, int pixels, boolean fromRight) throws ReflectiveOperationException {
        return (String) trimText.invoke(font.get(screen), text, pixels, fromRight);
    }

    public static boolean renderTextBox(Object target) {
        ChatInput editor = active;
        if (editor == null || editor.preview == null || ime.preview().isEmpty()) {
            return false;
        }
        try {
            if (editor.target() != target || !editor.canEdit(target)) {
                return false;
            }
            if ((Boolean) editor.textBox.drawBackground.invoke(target)) {
                int x = editor.textBox.x.getInt(target);
                int y = editor.textBox.y.getInt(target);
                int right = x + editor.textBox.width.getInt(target);
                int bottom = y + editor.textBox.height.getInt(target);
                editor.drawRect.invoke(null, x - 1, y - 1, right + 1, bottom + 1, 0xffa0a0a0);
                editor.drawRect.invoke(null, x, y, right, bottom, 0xff000000);
            }
            TextPreview frame = editor.preview;
            editor.drawText.invoke(editor.font.get(editor.screen), frame.text, frame.x, frame.y,
                    editor.textBox.color.getInt(target));
            editor.drawRect.invoke(null, frame.underlineStart, frame.y + 8,
                    frame.underlineEnd, frame.y + 9, 0xff80caff);
            editor.drawRect.invoke(null, frame.caret, frame.y - 1, frame.caret + 1, frame.y + 9, 0xffe8f5ff);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            disable(failure);
            return false;
        }
    }

    public static void renderMode(Object screen) {
        ChatInput editor = active;
        if (editor == null || editor.screen != screen || !editor.attached || editor.inputMode == null
                || System.nanoTime() - editor.modeChanged > 900_000_000L) {
            return;
        }
        try {
            int right = editor.width.getInt(screen) - 6;
            int left = right - editor.widthOf(editor.inputMode) - 10;
            editor.drawRect.invoke(null, left, 6, right, 21, 0xd0242830);
            editor.drawText.invoke(editor.font.get(screen), editor.inputMode, left + 5, 10, 0xffe8f5ff);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            disable(failure);
        }
    }

    public static void renderSign(Object screen, Runnable render) {
        ChatInput editor = active;
        if (editor == null || editor.screen != screen || editor.signLine == null) {
            render.run();
            return;
        }
        editor.drawingSign = true;
        try {
            render.run();
        } finally {
            editor.drawingSign = false;
        }
    }

    public static String[] signLinesForRender(String[] lines) {
        ChatInput editor = active;
        if (editor == null || !editor.drawingSign || ime.preview().isEmpty()) {
            return lines;
        }
        try {
            if (editor.signText.get(editor.input.get(editor.screen)) != lines) {
                return lines;
            }
            int line = editor.signLine.getInt(editor.screen);
            String composition = editor.signComposition(lines[line]);
            if (composition.isEmpty()) {
                return lines;
            }
            String[] display = lines.clone();
            display[line] += "\u00a7n" + composition + "\u00a7r";
            return display;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            disable(failure);
            return lines;
        }
    }

    private String signComposition(String text) {
        String composition = ime.preview();
        int available = Math.max(0, Math.min(composition.length(), 15 - text.length()));
        if (available > 0 && Character.isHighSurrogate(composition.charAt(available - 1))) {
            available--;
        }
        return composition.substring(0, available);
    }

    private Object target() throws IllegalAccessException {
        return genericTarget != null ? genericTarget : input.get(screen);
    }

    private boolean canEdit(Object target) throws ReflectiveOperationException {
        return target != null && (textBox == null || textBox.isEditable(target));
    }

    public static void textBoxLosingFocus(Object target) {
        if (!enabled) return;
        ChatInput editor = active;
        try {
            if (editor != null && editor.target() == target) {
                tick();
                close(editor.screen);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            disable(failure);
        }
    }

    public static boolean interceptTextBoxKey(Object target, char character, int key) {
        ChatInput editor = active;
        return editor != null && editor.genericTarget == target && interceptKey(editor.screen, character, key);
    }

    private int widthOf(String text) throws ReflectiveOperationException {
        return (Integer) textWidth.invoke(font.get(screen), text);
    }

    public static boolean isComposing(Object screen) {
        return active != null && active.screen == screen && active.attached && ime.isComposing();
    }

    public static boolean interceptKey(Object screen, char character, int key) {
        if (active != null && active.screen == screen) tick();
        if (!isComposing(screen)) {
            return false;
        }
        switch (key) {
            case 1:   // Escape
            case 14:  // Backspace
            case 15:  // Tab
            case 28:  // Enter
            case 57:  // Space
            case 156: // Numpad Enter
            case 199: // Home
            case 200: // Up
            case 201: // Page Up
            case 203: // Left
            case 205: // Right
            case 207: // End
            case 208: // Down
            case 209: // Page Down
            case 211: // Delete
                return true;
            default:
                return character >= ' ' && character != 127;
        }
    }

    public static void close(Object screen) {
        if (active == null || active.screen != screen) {
            return;
        }
        active = null;
        try {
            ime.detach();
        } catch (RuntimeException | LinkageError failure) {
            disable(failure);
        }
    }

    /** Drain native commits on the Minecraft client thread, before vanilla key processing. */
    public static void tick() {
        if (!enabled || active == null || !active.attached || ime == null) return;
        try {
            ime.drainCommits();
        } catch (RuntimeException | LinkageError failure) {
            disable(failure);
        }
    }

    private static void insert(String text) {
        ChatInput editor = active;
        if (editor == null || !editor.attached || text.isEmpty()) {
            return;
        }
        KeyboardTextRestriction.Scope scope = KeyboardTextRestriction.enterNativeCommit();
        try {
            editor.insertText(text);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not insert committed IME text", failure);
        } finally {
            KeyboardTextRestriction.exit(scope);
        }
    }

    private void insertText(String text) throws ReflectiveOperationException {
        Object target = target();
        if (!canEdit(target)) {
            return;
        }
        if (textBox == null) {
            String[] lines = (String[]) signText.get(target);
            int line = signLine.getInt(screen);
            StringBuilder value = new StringBuilder(lines[line]);
            // Apply the vanilla sign length limit and ChatAllowedCharacters rules.
            for (int index = 0; index < text.length() && value.length() < 15; index++) {
                char character = text.charAt(index);
                if (character != '\u00a7' && character >= ' ' && character != 127) {
                    if (Character.isHighSurrogate(character) && value.length() == 14) {
                        break;
                    }
                    value.append(character);
                }
            }
            lines[line] = value.toString();
            return;
        }
        if (clearSearch != null && clearSearch.getBoolean(screen)) {
            clearSearch.setBoolean(screen, false);
            textBox.setText.invoke(target, "");
        }
        textBox.writeText.invoke(target, text);
        if (refresh != null) {
            refresh.invoke(screen);
        }
    }

    private static void disable(Throwable failure) {
        active = null;
        unavailable = true;
        if (ime != null) {
            try {
                ime.detach();
            } catch (RuntimeException | LinkageError cleanup) {
                failure.addSuppressed(cleanup);
            }
        }
        LOGGER.log(Level.WARNING, "Japanese Chat Input could not start", failure);
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            try {
                Field field = owner.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // Continue with the Minecraft screen superclass.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters) throws NoSuchMethodException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            try {
                Method method = owner.getDeclaredMethod(name, parameters);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // A MOD text field can inherit the standard methods.
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static final class TextBox {
        final Field x;
        final Field y;
        final Field width;
        final Field height;
        final Field scroll;
        final Field enabled;
        final Field color;
        final Method focused;
        final Method visible;
        final Method drawBackground;
        final Method getText;
        final Method getCursor;
        final Method getSelection;
        final Method setText;
        final Method writeText;

        boolean isEditable(Object target) throws ReflectiveOperationException {
            return enabled.getBoolean(target) && (Boolean) focused.invoke(target) && (Boolean) visible.invoke(target);
        }

        TextBox(Class<?> type) throws ReflectiveOperationException {
            x = field(type, "field_146209_f");
            y = field(type, "field_146210_g");
            width = field(type, "field_146218_h");
            height = field(type, "field_146219_i");
            scroll = field(type, "field_146225_q");
            enabled = field(type, "field_146226_p");
            color = field(type, "field_146222_t");
            focused = method(type, "func_146206_l");
            visible = method(type, "func_146176_q");
            drawBackground = method(type, "func_146181_i");
            getText = method(type, "func_146179_b");
            getCursor = method(type, "func_146198_h");
            getSelection = method(type, "func_146186_n");
            setText = method(type, "func_146180_a", String.class);
            writeText = method(type, "func_146191_b", String.class);
        }
    }

    private static final class TextPreview {
        final String text;
        final int x;
        final int y;
        final int underlineStart;
        final int underlineEnd;
        final int caret;

        TextPreview(String text, int x, int y, int underlineStart, int underlineEnd, int caret) {
            this.text = text;
            this.x = x;
            this.y = y;
            this.underlineStart = underlineStart;
            this.underlineEnd = underlineEnd;
            this.caret = caret;
        }
    }
}
