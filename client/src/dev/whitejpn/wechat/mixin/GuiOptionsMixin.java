package dev.whitejpn.wechat.mixin;

import dev.whitejpn.wechat.OptionsBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.logging.Level;
import java.util.logging.Logger;

@Mixin(targets = "net.minecraft.client.gui.GuiOptions", remap = false)
public abstract class GuiOptionsMixin implements OptionsBridge.Host {
    @Unique private Object whitechat$button;

    @Override
    public void whitechat$addOptionsButton() {
        try {
            whitechat$button = OptionsBridge.addButton(this);
        } catch (ReflectiveOperationException error) {
            Logger.getLogger("WhiteChat").log(Level.WARNING, "Could not add the WhiteChat options button", error);
        }
    }

    @Inject(method = "func_146284_a(Lnet/minecraft/client/gui/GuiButton;)V", at = @At("HEAD"),
            cancellable = true, remap = false)
    private void whitechat$openSettings(@Coerce Object button, CallbackInfo ci) {
        if (button != null && button == whitechat$button) {
            ci.cancel();
            try {
                OptionsBridge.open(this);
            } catch (ReflectiveOperationException error) {
                Logger.getLogger("WhiteChat").log(Level.WARNING, "Could not open WhiteChat settings", error);
            }
        }
    }
}
