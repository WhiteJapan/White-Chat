package dev.whitejpn.wechat.mixin;

import dev.whitejpn.wechat.UpdateNotifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.Minecraft", remap = false)
public abstract class UpdateNoticeMixin {
    @Inject(method = "func_71407_l()V", at = @At("TAIL"), remap = false)
    private void whitechat$notifyUpdate(CallbackInfo ci) {
        UpdateNotifier.tick(this);
    }
}
