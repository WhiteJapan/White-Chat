package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.whitejpn.wechat.ChatBridge;
import dev.whitejpn.wechat.ChatEmoji;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Mixin(targets = "net.minecraft.client.gui.GuiTextField", remap = false)
public abstract class CommandTextColorMixin {
    @WrapOperation(method = "func_146194_f()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/FontRenderer;func_78261_a(Ljava/lang/String;III)I", ordinal = 0),
            remap = false)
    private int whitechat$drawBeforeCursor(@Coerce Object font, String text, int x, int y, int color,
                                          Operation<Integer> draw) {
        return whitechat$drawText(font, text, x, y, color, draw, false);
    }

    @WrapOperation(method = "func_146194_f()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/FontRenderer;func_78261_a(Ljava/lang/String;III)I", ordinal = 1),
            remap = false)
    private int whitechat$drawAfterCursor(@Coerce Object font, String text, int x, int y, int color,
                                         Operation<Integer> draw) {
        return whitechat$drawText(font, text, x, y, color, draw, true);
    }

    @Unique
    private int whitechat$drawText(Object font, String text, int x, int y, int color, Operation<Integer> draw,
                                   boolean afterCursor) {
        if (!ChatBridge.isDrawingChatInput(this)) {
            return draw.call(font, text, x, y, color);
        }
        return ChatEmoji.drawLine(font, ChatBridge.colorInput(this, text, afterCursor), x, y, color,
                (part, left, top, tint) -> draw.call(font, part, left, top, tint));
    }

    @WrapOperation(method = "func_146194_f()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/FontRenderer;func_78269_a(Ljava/lang/String;I)Ljava/lang/String;"),
            require = 0, remap = false)
    private String whitechat$trimEmojiInput(@Coerce Object font, String text, int pixels, Operation<String> trim) {
        if (ChatBridge.isDrawingChatInput(this)) {
            String visible = ChatEmoji.trimInput(text, glyphs -> trim.call(font, glyphs, pixels));
            if (visible != null) {
                return visible;
            }
        }
        return trim.call(font, text, pixels);
    }
}
