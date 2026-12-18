package dev.whitejpn.wechat.mixin;

import dev.whitejpn.chatime.ChatInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.Minecraft", remap = false)
public abstract class TextInputScreenChangeMixin {
    @Inject(method = "func_147108_a(Lnet/minecraft/client/gui/GuiScreen;)V", at = @At("HEAD"), remap = false)
    private void chatime$leaveTextField(CallbackInfo info) {
        ChatInput.screenOpening();
    }
}
