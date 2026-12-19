package dev.whitejpn.wechat.mixin;

import dev.whitejpn.wechat.SdlSessionControl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "me.eigenraven.lwjgl3ify.client.TextFieldHandler", remap = false, priority = 2000)
public abstract class SdlNativeSessionMixin {
    @Inject(method = "lambda$beginTextInput$0()V", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void whitechat$preventNativeStart(CallbackInfo ci) {
        if (SdlSessionControl.blockStart()) ci.cancel();
    }
}
