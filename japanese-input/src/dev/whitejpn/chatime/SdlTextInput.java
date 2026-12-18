package dev.whitejpn.chatime;

import java.lang.reflect.Method;
import java.util.logging.Level;
import java.util.logging.Logger;

final class SdlTextInput {
    private static SdlTextInput handler;
    private static Object fallbackTarget;
    private static boolean disabled;

    private final Method isActive;
    private final Method setFocus;
    private final Method begin;
    private final Method end;
    private final Method updateArea;

    private SdlTextInput() throws ReflectiveOperationException {
        Class<?> type = Class.forName("me.eigenraven.lwjgl3ify.client.TextFieldHandler");
        Class<?> field = Class.forName("net.minecraft.client.gui.GuiTextField");
        isActive = type.getMethod("isTextInputActive");
        setFocus = type.getMethod("setFocusedTextField", field);
        begin = type.getMethod("beginTextInput");
        end = type.getMethod("endTextInput", field);
        updateArea = type.getMethod("updateTextInputArea");
    }

    static void focus(Object target) throws ReflectiveOperationException {
        if (disabled) {
            return;
        }
        if (handler == null) {
            handler = new SdlTextInput();
        }
        if (fallbackTarget != target) {
            clear();
        }
        if (disabled) {
            return;
        }
        handler.setFocus.invoke(null, target);
        if (!(Boolean) handler.isActive.invoke(null)) {
            handler.begin.invoke(null);
            fallbackTarget = target;
        }
        handler.updateArea.invoke(null);
    }

    static void beforeFocusLoss(Object target) {
        if (fallbackTarget == target) {
            // lwjgl3ify's setFocused hook will release this input session.
            fallbackTarget = null;
        }
    }

    static void clear() {
        Object target = fallbackTarget;
        if (target == null) {
            return;
        }
        fallbackTarget = null;
        try {
            handler.end.invoke(null, target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            disable(failure);
        }
    }

    static void disable(Throwable failure) {
        if (!disabled) {
            disabled = true;
            Logger.getLogger("WhiteChat").log(Level.WARNING, "Could not enable lwjgl3ify text input for a MOD field",
                    failure);
        }
    }
}
