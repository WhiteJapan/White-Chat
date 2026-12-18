package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.whitejpn.chatime.ChatInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.client.gui.GuiTextField", priority = 1200, remap = false)
public abstract class TextFieldPreviewMixin {
    @Shadow(remap = false) private boolean field_146213_o;

    @Inject(method = "func_146195_b(Z)V", at = @At("HEAD"), remap = false)
    private void chatime$releaseSdlFocus(boolean focused, CallbackInfo info) {
        if (!focused && field_146213_o) {
            ChatInput.textBoxLosingFocus(this);
        }
    }

    @WrapMethod(method = "func_146194_f()V", remap = false)
    private void chatime$renderPreview(Operation<Void> draw) {
        ChatInput.observeTextBox(this);
        if (!ChatInput.renderTextBox(this)) {
            draw.call();
        }
    }

    @Inject(method = "func_146201_a(CI)Z", at = @At("HEAD"), cancellable = true, remap = false)
    private void chatime$interceptTextKey(char character, int key, CallbackInfoReturnable<Boolean> info) {
        if (ChatInput.interceptTextBoxKey(this, character, key)) {
            info.setReturnValue(true);
        }
    }
}
