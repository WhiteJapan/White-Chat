package dev.whitejpn.wechat.mixin;

import dev.whitejpn.wechat.WhiteChatScreen;
import dev.whitejpn.wechat.OptionsBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.GuiScreen", remap = false)
public abstract class WhiteChatScreenMixin implements WhiteChatScreen.Host {
    @Unique private WhiteChatScreen whitechat$settings;

    @Override
    public void whitechat$attach(WhiteChatScreen settings) {
        whitechat$settings = settings;
    }

    @Inject(method = "func_146280_a(Lnet/minecraft/client/Minecraft;II)V", at = @At("TAIL"), remap = false)
    private void whitechat$finishLayout(@Coerce Object minecraft, int width, int height, CallbackInfo ci) {
        dev.whitejpn.wechat.WhiteChatSettings.load();
        dev.whitejpn.wechat.SdlSessionControl.enforce();
        Object screen = this;
        if (screen instanceof OptionsBridge.Host) {
            ((OptionsBridge.Host) screen).whitechat$addOptionsButton();
        }
    }

    @Inject(method = "func_73863_a(IIF)V", at = @At("TAIL"), remap = false)
    private void whitechat$draw(int x, int y, float ticks, CallbackInfo ci) {
        if (whitechat$settings != null) {
            whitechat$settings.draw(x, y);
        }
    }

    @Inject(method = "func_73864_a(III)V", at = @At("TAIL"), remap = false)
    private void whitechat$click(int x, int y, int button, CallbackInfo ci) {
        if (whitechat$settings != null && button == 0) {
            whitechat$settings.click(x, y);
        }
    }

    @Inject(method = "func_146273_a(IIIJ)V", at = @At("TAIL"), remap = false)
    private void whitechat$drag(int x, int y, int button, long elapsed, CallbackInfo ci) {
        if (whitechat$settings != null && button == 0) {
            whitechat$settings.drag(x, y);
        }
    }

    @Inject(method = "func_73869_a(CI)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void whitechat$escape(char value, int key, CallbackInfo ci) {
        if (whitechat$settings != null && whitechat$settings.key(value, key)) {
            ci.cancel();
        }
    }
}
