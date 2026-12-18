package dev.whitejpn.wechat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public final class ChatBridge {
    private static final int ROW_HEIGHT = 12;
    private static final ThreadLocal<Highlight> HIGHLIGHT = new ThreadLocal<>();
    private static final ClassValue<ChatBridge> ACCESS = new ClassValue<ChatBridge>() {
        @Override
        protected ChatBridge computeValue(Class<?> type) {
            try {
                return new ChatBridge(type);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Minecraft 1.7.10 chat methods are unavailable", e);
            }
        }
    };

    private final Field input;
    private final Field width;
    private final Field height;
    private final Field font;
    private final Field inputScroll;
    private final Method request;
    private final Method getText;
    private final Method getCursor;
    private final Method setText;
    private final Method setCursor;
    private final Method textWidth;
    private final Method trim;
    private final Method drawText;
    private final Method drawRect;
    private final Method shiftDown;

    private ChatBridge(Class<?> type) throws ReflectiveOperationException {
        input = field(type, "field_146415_a");
        width = field(type, "field_146294_l");
        height = field(type, "field_146295_m");
        font = field(type, "field_146289_q");
        request = method(type, "func_146405_a", String.class, String.class);
        Class<?> inputType = input.getType();
        inputScroll = field(inputType, "field_146225_q");
        getText = method(inputType, "func_146179_b");
        getCursor = method(inputType, "func_146198_h");
        setText = method(inputType, "func_146180_a", String.class);
        setCursor = method(inputType, "func_146190_e", int.class);
        Class<?> fontType = font.getType();
        textWidth = method(fontType, "func_78256_a", String.class);
        trim = method(fontType, "func_78269_a", String.class, int.class);
        drawText = method(fontType, "func_78276_b", String.class, int.class, int.class, int.class);
        drawRect = method(type, "func_73734_a", int.class, int.class, int.class, int.class, int.class);
        shiftDown = method(type, "func_146272_n");
    }

    public static ChatBridge forScreen(Object screen) {
        return ACCESS.get(screen.getClass());
    }

    public void sync(Object screen, ChatCompletionCore state, long time) {
        Object textBox = read(input, screen);
        if (textBox != null) {
            state.update((String) call(getText, textBox), (Integer) call(getCursor, textBox), time, WhiteChatSettings.emojiCompletion());
        }
    }

    public void drawInput(Object box, ChatCompletionCore state, Runnable draw) {
        Highlight previous = HIGHLIGHT.get();
        String text = (String) call(getText, box);
        HIGHLIGHT.set(new Highlight(box, state.syntaxColors(text), (Integer) read(inputScroll, box),
                (Integer) call(getCursor, box)));
        try {
            draw.run();
        } finally {
            if (previous == null) {
                HIGHLIGHT.remove();
            } else {
                HIGHLIGHT.set(previous);
            }
        }
    }

    public static boolean isDrawingChatInput(Object box) {
        Highlight highlight = HIGHLIGHT.get();
        return highlight != null && highlight.box == box;
    }

    public static String colorInput(Object box, String visible, boolean afterCursor) {
        Highlight highlight = HIGHLIGHT.get();
        if (highlight == null || highlight.box != box) {
            return visible;
        }
        int start = afterCursor ? highlight.cursor : highlight.scroll;
        if (start < 0 || start + visible.length() > highlight.colors.length) {
            return visible;
        }
        StringBuilder styled = new StringBuilder(visible.length());
        char last = 0;
        for (int i = 0; i < visible.length(); i++) {
            char color = highlight.colors[start + i];
            if (color != last) {
                styled.append('\u00a7').append(color == 0 ? 'r' : color);
                last = color;
            }
            styled.append(visible.charAt(i));
        }
        return styled.toString();
    }

    private static final class Highlight {
        final Object box;
        final char[] colors;
        final int scroll;
        final int cursor;

        Highlight(Object box, char[] colors, int scroll, int cursor) {
            this.box = box;
            this.colors = colors;
            this.scroll = scroll;
            this.cursor = cursor;
        }
    }

    public void send(Object screen, String query) {
        if (query != null) {
            String lower = query.toLowerCase(java.util.Locale.ROOT);
            if (query.length() <= 93 && (lower.startsWith("//set ") || lower.startsWith("//replace ")
                    || lower.matches("//(?:copy|cut|paste) .*-[a-z]*m[a-z]* [^ ]*"))) {
                query += "~wechat";
            }
            call(request, screen, query, "");
        }
    }

    public static String[] forgeMatches() {
        Field matches = ForgeCompletion.MATCHES;
        if (matches == null) {
            return null;
        }
        Object handler = read(ForgeCompletion.INSTANCE, null);
        return (String[]) read(matches, handler);
    }

    private static final class ForgeCompletion {
        private static final Field INSTANCE;
        private static final Field MATCHES;

        static {
            Field instance = null;
            Field matches = null;
            try {
                Class<?> type = Class.forName("net.minecraftforge.client.ClientCommandHandler");
                instance = type.getField("instance");
                matches = type.getField("latestAutoComplete");
            } catch (ReflectiveOperationException ignored) {
                // The server completion path is still available without this Forge hook.
            }
            INSTANCE = instance;
            MATCHES = matches;
        }
    }

    public void apply(Object screen, ChatCompletionCore.Replacement replacement) {
        if (replacement != null) {
            Object textBox = read(input, screen);
            call(setText, textBox, replacement.text);
            call(setCursor, textBox, replacement.cursor);
        }
    }

    public boolean isShiftDown() {
        return (Boolean) call(shiftDown, null);
    }

    public void draw(Object screen, ChatCompletionCore state) {
        Object renderer = read(font, screen);
        int viewWidth = (Integer) read(width, screen);
        int viewHeight = (Integer) read(height, screen);
        Panel panel = panel(screen, state);
        if (panel == null) {
            return;
        }
        String suffix = state.inlineSuffix();
        if (!suffix.isEmpty()) {
            Object box = read(input, screen);
            String text = (String) call(getText, box);
            int scroll = (Integer) read(inputScroll, box);
            int x = 4 + (Integer) call(textWidth, renderer, text.substring(Math.min(scroll, text.length())));
            if (x < viewWidth - 4) {
                String visible = (String) call(trim, renderer, suffix, viewWidth - x - 4);
                call(drawText, renderer, visible, x, viewHeight - 12, 0x889399);
            }
        }
        rect(panel.x, panel.top, panel.x + panel.width, panel.bottom(), WhiteChatSettings.background());
        if (state.firstVisible() > 0) {
            rect(panel.x + 4, panel.top, panel.x + panel.width - 4, panel.top + 1, 0xff80a8b2);
        }
        if (state.firstVisible() + panel.rows < state.candidates().size()) {
            rect(panel.x + 4, panel.bottom() - 1, panel.x + panel.width - 4, panel.bottom(), 0xff80a8b2);
        }
        for (int row = 0; row < panel.rows; row++) {
            int index = state.firstVisible() + row;
            int y = panel.top + 2 + row * ROW_HEIGHT;
            boolean selected = !state.waitingForMatches() && index == state.selected();
            if (selected) {
                rect(panel.x + 1, y, panel.x + panel.width - 1, y + ROW_HEIGHT, WhiteChatSettings.selection());
                rect(panel.x + 1, y, panel.x + 3, y + ROW_HEIGHT, WhiteChatSettings.accent());
            }
            String entry = state.candidates().get(index);
            String label = (String) call(trim, renderer, entry,
                    panel.width - 13 - (state.completingEmoji() ? ChatEmoji.ADVANCE + 4 : 0));
            int color = selected ? WhiteChatSettings.selectedText() : WhiteChatSettings.candidateText();
            if (state.waitingForMatches()) {
                color = (color & 0xffffff) | (((color >>> 24) * 2 / 3) << 24);
            }
            if (WhiteChatSettings.isTextVisible(color)) {
                if (state.completingEmoji()) {
                    ChatEmoji.drawLine(renderer, ChatEmoji.standardEmoji(entry) + " " + label,
                            panel.x + 7, y + 2, color,
                            (part, left, top, tint) -> (Integer) call(drawText, renderer, part, left, top, tint));
                } else {
                    call(drawText, renderer, label, panel.x + 7, y + 2, color);
                }
            }
        }
    }

    public int candidateAt(Object screen, ChatCompletionCore state, int x, int y) {
        Panel panel = panel(screen, state);
        if (panel == null || x < panel.x || x >= panel.x + panel.width
                || y < panel.top + 2 || y >= panel.bottom() - 2) {
            return -1;
        }
        return state.firstVisible() + (y - panel.top - 2) / ROW_HEIGHT;
    }

    private Panel panel(Object screen, ChatCompletionCore state) {
        int rows = Math.min(state.candidates().size(), ChatCompletionCore.VISIBLE_ROWS);
        int viewWidth = (Integer) read(width, screen);
        int top = (Integer) read(height, screen) - 16 - rows * ROW_HEIGHT - 4;
        if (rows == 0 || viewWidth < 35 || top < 1) {
            return null;
        }
        Object renderer = read(font, screen);
        int panelWidth = 64;
        for (String entry : state.candidates().subList(state.firstVisible(), state.firstVisible() + rows)) {
            panelWidth = Math.max(panelWidth, (Integer) call(textWidth, renderer, entry) + 16 + (state.completingEmoji() ? ChatEmoji.ADVANCE + 4 : 0));
        }
        panelWidth = Math.min(panelWidth, viewWidth - 10);
        String before = state.textBeforeArgument();
        int scroll = (Integer) read(inputScroll, read(input, screen));
        int anchor = 5 + (Integer) call(textWidth, renderer, before.substring(Math.min(scroll, before.length())));
        return new Panel(Math.min(anchor, viewWidth - panelWidth - 5), top, panelWidth, rows);
    }

    private static final class Panel {
        private final int x;
        private final int top;
        private final int width;
        private final int rows;

        private Panel(int x, int top, int width, int rows) {
            this.x = x;
            this.top = top;
            this.width = width;
            this.rows = rows;
        }

        private int bottom() {
            return top + rows * ROW_HEIGHT + 4;
        }
    }

    private void rect(int x, int y, int right, int bottom, int color) {
        call(drawRect, null, x, y, right, bottom, color);
    }

    static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            try {
                Field field = owner.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // A chat subclass can inherit the field.
            }
        }
        throw new NoSuchFieldException(name);
    }

    static Method method(Class<?> type, String name, Class<?>... parameters) throws NoSuchMethodException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            try {
                Method method = owner.getDeclaredMethod(name, parameters);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                // Search the base screen and GUI classes.
            }
        }
        throw new NoSuchMethodException(name);
    }

    static Object read(Field field, Object owner) {
        try {
            return field.get(owner);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not read " + field.getName(), e);
        }
    }

    static Object call(Method method, Object owner, Object... arguments) {
        try {
            return method.invoke(owner, arguments);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not call " + method.getName(), e);
        }
    }
}
