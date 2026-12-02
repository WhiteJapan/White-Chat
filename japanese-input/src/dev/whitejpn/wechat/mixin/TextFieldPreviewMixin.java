package dev.whitejpn.wechat.mixin;

import dev.whitejpn.chatime.ChatInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.GuiTextField", remap = false)
public abstract class TextFieldPreviewMixin {
    @Inject(method = "func_146194_f()V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/FontRenderer;func_78269_a(Ljava/lang/String;I)Ljava/lang/String;"),
            cancellable = true, remap = false)
    private void chatime$renderPreview(CallbackInfo info) {
        if (ChatInput.renderTextBox(this)) {
            info.cancel();
        }
    }
}
