package dev.whitejpn.wechat;

import cpw.mods.fml.common.FMLCommonHandler;

import java.lang.reflect.Field;
import java.util.List;

public final class OptionsBridge {
    public interface Host {
        void whitechat$addOptionsButton();
    }

    private static final int BUTTON_WIDTH = 150;
    private static final int BUTTON_HEIGHT = 20;

    private OptionsBridge() {
    }

    public static Object addButton(Object screen) throws ReflectiveOperationException {
        Class<?> type = screen.getClass();
        @SuppressWarnings("unchecked")
        List<Object> buttons = (List<Object>) ChatBridge.read(ChatBridge.field(type, "field_146292_n"), screen);
        int width = (Integer) ChatBridge.read(ChatBridge.field(type, "field_146294_l"), screen);
        Class<?> buttonType = Class.forName("net.minecraft.client.gui.GuiButton");
        Field id = ChatBridge.field(buttonType, "field_146127_k");
        Field x = ChatBridge.field(buttonType, "field_146128_h");
        Field y = ChatBridge.field(buttonType, "field_146129_i");
        Field buttonWidth = ChatBridge.field(buttonType, "field_146120_f");
        Field buttonHeight = ChatBridge.field(buttonType, "field_146121_g");
        int buttonId = 5100;
        Object done = null;
        for (Object button : buttons) {
            int existingId = id.getInt(button);
            buttonId = Math.max(buttonId, existingId + 1);
            if (existingId == 200) {
                done = button;
            }
        }
        int doneY = done == null ? Integer.MAX_VALUE : y.getInt(done);
        int size = Math.min(BUTTON_WIDTH, Math.max(40, (width - 16) / 2));
        int buttonX = width / 2 + 5;
        int buttonY = -1;
        for (Object button : buttons) {
            int row = y.getInt(button);
            if (x.getInt(button) < width / 2 && row > buttonY && row + BUTTON_HEIGHT <= doneY
                    && isFree(buttons, x, y, buttonWidth, buttonHeight, buttonX, row, size)) {
                buttonY = row;
            }
        }
        if (buttonY < 0) {
            int leftColumn = width / 2 - size - 5;
            for (Object button : buttons) {
                int row = y.getInt(button);
                if (x.getInt(button) > width / 2 && row > buttonY && row + BUTTON_HEIGHT <= doneY
                        && isFree(buttons, x, y, buttonWidth, buttonHeight, leftColumn, row, size)) {
                    buttonX = leftColumn;
                    buttonY = row;
                }
            }
        }
        if (buttonY < 0) {
            int height = (Integer) ChatBridge.read(ChatBridge.field(type, "field_146295_m"), screen);
            int row = Math.min(height - BUTTON_HEIGHT - 3, done == null ? height - 24 : doneY + 24);
            buttonX = (width - size) / 2;
            for (int candidate = row; candidate >= 4; candidate--) {
                if (isFree(buttons, x, y, buttonWidth, buttonHeight, buttonX, candidate, size)) {
                    buttonY = candidate;
                    break;
                }
            }
            if (buttonY < 0) {
                return null;
            }
        }
        Object button = buttonType.getConstructor(int.class, int.class, int.class, int.class, int.class, String.class)
                .newInstance(buttonId, buttonX, buttonY, size, BUTTON_HEIGHT, "WhiteChat");
        buttons.add(button);
        return button;
    }

    private static boolean isFree(List<Object> buttons, Field x, Field y, Field width, Field height,
                                  int buttonX, int buttonY, int size) throws IllegalAccessException {
        for (Object button : buttons) {
            int left = x.getInt(button);
            int top = y.getInt(button);
            if (buttonX < left + width.getInt(button) && buttonX + size > left
                    && buttonY < top + height.getInt(button) && buttonY + BUTTON_HEIGHT > top) {
                return false;
            }
        }
        return true;
    }

    public static void open(Object parent) throws ReflectiveOperationException {
        Class<?> screenType = Class.forName("net.minecraft.client.gui.GuiScreen");
        Object screen = screenType.getConstructor().newInstance();
        boolean japanese = "ja_JP".equalsIgnoreCase(FMLCommonHandler.instance().getCurrentLanguage());
        ((WhiteChatScreen.Host) screen).whitechat$attach(new WhiteChatScreen(screen, parent, japanese));
        show(parent, screen);
    }

    static void show(Object current, Object next) throws ReflectiveOperationException {
        Class<?> screenType = Class.forName("net.minecraft.client.gui.GuiScreen");
        Field minecraft = ChatBridge.field(screenType, "field_146297_k");
        Object client = minecraft.get(current);
        ChatBridge.method(minecraft.getType(), "func_147108_a", screenType).invoke(client, next);
    }
}
