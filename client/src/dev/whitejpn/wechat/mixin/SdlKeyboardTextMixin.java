package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.whitejpn.wechat.KeyboardTextRestriction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.GuiTextField", priority = 2000, remap = false)
public abstract class SdlKeyboardTextMixin {
    @Shadow(remap = false) private boolean field_146213_o;
    @Inject(method = "func_146195_b(Z)V", at = @At("RETURN"), remap = false)
    private void whitechat$enforceAfterFocus(boolean focused, CallbackInfo ci) {
        dev.whitejpn.wechat.SdlSessionControl.enforce();
    }

    @WrapMethod(method = "func_146201_a(CI)Z", remap = false)
    private boolean whitechat$scopeKeyboard(char character, int key, Operation<Boolean> original) {
        if (field_146213_o && dev.whitejpn.wechat.TomImeCompat.rejectRawCharacter(character, key)) return true;
        KeyboardTextRestriction.Scope previous = KeyboardTextRestriction.enter(character);
        try {
            return original.call(character, key);
        } finally {
            KeyboardTextRestriction.exit(previous);
        }
    }

    @WrapMethod(method = "func_146191_b(Ljava/lang/String;)V", remap = false)
    private void whitechat$limitKeyboardText(String text, Operation<Void> original) {
        String filtered = KeyboardTextRestriction.filterWrite(text);
        // An empty write can delete selected text. Ignore an entirely rejected commit.
        if (KeyboardTextRestriction.skipWrite(text, filtered)) return;
        original.call(filtered);
    }
}
