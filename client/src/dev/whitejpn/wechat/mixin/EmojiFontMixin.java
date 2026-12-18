package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.whitejpn.wechat.ChatEmoji;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.gui.FontRenderer", priority = 1200, remap = false)
public abstract class EmojiFontMixin {
    // SignPicture replaces the direct call in GuiNewChat but still uses this method for text.
    @WrapMethod(method = "func_78261_a(Ljava/lang/String;III)I", remap = false)
    private int whitechat$drawReceivedEmoji(String text, int x, int y, int tint, Operation<Integer> original) {
        if (!ChatEmoji.isDrawingReceivedChat()) {
            return original.call(text, x, y, tint);
        }
        return ChatEmoji.drawLine(this, text, x, y, tint, true,
                (part, left, top, color) -> original.call(part, left, top, color));
    }

    @Inject(method = "func_78263_a(C)I", at = @At("HEAD"), cancellable = true, remap = false)
    private void whitechat$measureEmoji(char character, CallbackInfoReturnable<Integer> info) {
        if (ChatEmoji.isGlyph(character)) {
            info.setReturnValue(ChatEmoji.ADVANCE);
        }
    }
}
