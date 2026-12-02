package dev.whitejpn.wechat.mixin;

import dev.whitejpn.chatime.ChatInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = {
        "net.minecraft.client.gui.GuiChat",
        "net.minecraft.client.gui.GuiRepair",
        "net.minecraft.client.gui.inventory.GuiContainerCreative",
        "net.minecraft.client.gui.inventory.GuiEditSign"
}, priority = 1200, remap = false)
public abstract class EditorScreenMixin {
    @Inject(method = "func_73866_w_()V", at = @At("TAIL"), remap = false)
    private void chatime$open(CallbackInfo info) {
        ChatInput.update(this);
    }

    @Inject(method = "func_73863_a(IIF)V", at = @At("HEAD"), remap = false)
    private void chatime$update(int mouseX, int mouseY, float partialTicks, CallbackInfo info) {
        ChatInput.update(this);
    }

    @Inject(method = "func_73863_a(IIF)V", at = @At("TAIL"), remap = false)
    private void chatime$showMode(int mouseX, int mouseY, float partialTicks, CallbackInfo info) {
        ChatInput.renderMode(this);
    }

    @Inject(method = "func_73869_a(CI)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void chatime$imeKey(char character, int key, CallbackInfo info) {
        if (ChatInput.interceptKey(this, character, key)) {
            info.cancel();
        }
    }

    @Inject(method = "func_146281_b()V", at = @At("HEAD"), remap = false)
    private void chatime$close(CallbackInfo info) {
        ChatInput.close(this);
    }
}
