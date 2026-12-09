package dev.whitejpn.wechat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ChatHistory {
    private static final ClassValue<Access> ACCESS = new ClassValue<Access>() {
        @Override
        protected Access computeValue(Class<?> type) {
            try {
                return new Access(type);
            } catch (ReflectiveOperationException error) {
                Logger.getLogger("WhiteChat").log(Level.WARNING, "Minecraft 1.7.10 chat history is unavailable", error);
                return null;
            }
        }
    };

    private ChatHistory() {
    }

    public static int commandStep(Object screen, int step) {
        Access access = ACCESS.get(screen.getClass());
        if (access == null) {
            return step;
        }
        Object minecraft = ChatBridge.read(access.minecraft, screen);
        Object hud = ChatBridge.read(access.hud, minecraft);
        Object chat = ChatBridge.call(access.chat, hud);
        @SuppressWarnings("unchecked")
        List<String> history = (List<String>) ChatBridge.call(access.messages, chat);
        return commandStep(history, (Integer) ChatBridge.read(access.cursor, screen), step);
    }

    static int commandStep(List<String> history, int cursor, int step) {
        if (step != -1 && step != 1) {
            return step;
        }
        for (int index = cursor + step; index >= 0 && index < history.size(); index += step) {
            if (history.get(index).startsWith("/")) {
                return index - cursor;
            }
        }
        // Vanilla restores the unsent text at the end of the list.
        return step > 0 ? Math.max(0, history.size() - cursor) : 0;
    }

    private static final class Access {
        final Field minecraft;
        final Field hud;
        final Field cursor;
        final Method chat;
        final Method messages;

        Access(Class<?> type) throws ReflectiveOperationException {
            minecraft = ChatBridge.field(type, "field_146297_k");
            hud = ChatBridge.field(minecraft.getType(), "field_71456_v");
            cursor = ChatBridge.field(type, "field_146416_h");
            chat = ChatBridge.method(hud.getType(), "func_146158_b");
            messages = ChatBridge.method(chat.getReturnType(), "func_146238_c");
        }
    }
}
