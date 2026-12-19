package dev.whitejpn.wechat.mixin;

import dev.whitejpn.wechat.SdlSessionControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.Minecraft", remap = false, priority = 2000)
public abstract class SdlSessionTickMixin {
    @Inject(method = "func_71407_l()V", at = @At("HEAD"), remap = false)
    private void whitechat$verifyNativeSession(CallbackInfo ci) {
        SdlSessionControl.poll();
        dev.whitejpn.chatime.ChatInput.tick();
    }
}
