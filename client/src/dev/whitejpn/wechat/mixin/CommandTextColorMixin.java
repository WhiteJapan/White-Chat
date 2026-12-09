package dev.whitejpn.wechat.mixin;

import dev.whitejpn.wechat.ChatBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(targets = "net.minecraft.client.gui.GuiTextField", remap = false)
public abstract class CommandTextColorMixin {
    @ModifyArg(method = "func_146194_f()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/FontRenderer;func_78261_a(Ljava/lang/String;III)I", ordinal = 0),
            index = 0, remap = false)
    private String whitechat$colorBeforeCursor(String visible) {
        return ChatBridge.colorInput(this, visible, false);
    }

    @ModifyArg(method = "func_146194_f()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/FontRenderer;func_78261_a(Ljava/lang/String;III)I", ordinal = 1),
            index = 0, remap = false)
    private String whitechat$colorAfterCursor(String visible) {
        return ChatBridge.colorInput(this, visible, true);
    }
}
