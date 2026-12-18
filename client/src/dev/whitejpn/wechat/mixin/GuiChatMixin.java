package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.whitejpn.chatime.ChatInput;
import dev.whitejpn.wechat.ChatBridge;
import dev.whitejpn.wechat.ChatCompletionCore;
import dev.whitejpn.wechat.ChatHistory;
import dev.whitejpn.wechat.WhiteChatSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.logging.Level;
import java.util.logging.Logger;

@Mixin(targets = "net.minecraft.client.gui.GuiChat", remap = false)
public abstract class GuiChatMixin {
    @Unique private ChatCompletionCore wechat$state;
    @Unique private boolean wechat$disabled;
    @Unique private int wechat$mouseX = -1;
    @Unique private int wechat$mouseY = -1;

    @Inject(method = "func_73866_w_()V", at = @At("TAIL"), remap = false)
    private void whitechat$loadSettings(CallbackInfo ci) {
        WhiteChatSettings.load();
    }

    @ModifyVariable(method = "func_146402_a(I)V", at = @At("HEAD"), argsOnly = true,
            ordinal = 0, remap = false)
    private int whitechat$historyStep(int step) {
        return WhiteChatSettings.commandsOnly() ? ChatHistory.commandStep(this, step) : step;
    }

    @Unique
    private ChatCompletionCore wechat$state() {
        if (wechat$state == null) {
            wechat$state = new ChatCompletionCore();
        }
        return wechat$state;
    }

    @WrapOperation(method = "func_73863_a(IIF)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/GuiTextField;func_146194_f()V"), remap = false)
    private void wechat$drawCommandInput(@Coerce Object box, Operation<Void> original) {
        if (wechat$disabled || ChatInput.isComposing(this)) {
            original.call(box);
            return;
        }
        ChatBridge bridge;
        try {
            bridge = ChatBridge.forScreen(this);
        } catch (IllegalStateException error) {
            wechat$disable(error);
            original.call(box);
            return;
        }
        bridge.drawInput(box, wechat$state(), () -> original.call(box));
    }

    @Inject(method = "func_146405_a(Ljava/lang/String;Ljava/lang/String;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/client/ClientCommandHandler;autoComplete(Ljava/lang/String;Ljava/lang/String;)V",
            shift = At.Shift.AFTER), require = 0, remap = false)
    private void whitechat$receiveForgeMatches(String text, String suffix, CallbackInfo ci) {
        if (!wechat$disabled && wechat$state != null) {
            wechat$state.receiveClientMatches(ChatBridge.forgeMatches());
        }
    }

    @Inject(method = "func_146406_a([Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void wechat$receive(String[] candidates, CallbackInfo ci) {
        if (wechat$disabled || wechat$state == null) {
            return;
        }
        try {
            ChatBridge.forScreen(this).sync(this, wechat$state, System.nanoTime() / 1000000L);
            if (wechat$state.receive(candidates)) {
                ci.cancel();
            }
        } catch (IllegalStateException error) {
            wechat$disable(error);
        }
    }

    @Inject(method = "func_73863_a(IIF)V", at = @At("TAIL"), remap = false)
    private void wechat$draw(int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        if (wechat$disabled || ChatInput.isComposing(this)) {
            return;
        }
        try {
            ChatBridge bridge = ChatBridge.forScreen(this);
            long now = System.nanoTime() / 1000000L;
            bridge.sync(this, wechat$state(), now);
            bridge.send(this, wechat$state.request(now, false));
            if (wechat$mouseX >= 0 && (mouseX != wechat$mouseX || mouseY != wechat$mouseY)) {
                int index = bridge.candidateAt(this, wechat$state, mouseX, mouseY);
                if (index >= 0 && !wechat$state.waitingForMatches()) {
                    wechat$state.select(index);
                }
            }
            wechat$mouseX = mouseX;
            wechat$mouseY = mouseY;
            bridge.draw(this, wechat$state);
        } catch (IllegalStateException error) {
            wechat$disable(error);
        }
    }

    @Inject(method = "func_73864_a(III)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void wechat$click(int x, int y, int button, CallbackInfo ci) {
        if (wechat$disabled || wechat$state == null || button != 0 || ChatInput.isComposing(this)) {
            return;
        }
        try {
            long now = System.nanoTime() / 1000000L;
            ChatBridge bridge = ChatBridge.forScreen(this);
            bridge.sync(this, wechat$state, now);
            int index = bridge.candidateAt(this, wechat$state, x, y);
            if (index >= 0) {
                if (!wechat$state.waitingForMatches()) {
                    wechat$state.select(index);
                    bridge.apply(this, wechat$state.accept(now, false));
                }
                ci.cancel();
            }
        } catch (IllegalStateException error) {
            wechat$disable(error);
        }
    }

    @WrapOperation(method = "func_146274_d()V", at = {
            @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventDWheel()I"),
            @At(value = "INVOKE", target = "Lorg/lwjglx/input/Mouse;getEventDWheel()I")
    }, require = 0, remap = false)
    private int wechat$scroll(Operation<Integer> original) {
        int delta = original.call();
        if (delta != 0 && !wechat$disabled && wechat$state != null && !ChatInput.isComposing(this)) {
            try {
                if (ChatBridge.forScreen(this).candidateAt(this, wechat$state, wechat$mouseX, wechat$mouseY) >= 0) {
                    wechat$state.scroll(delta > 0 ? -1 : 1);
                    return 0;
                }
            } catch (IllegalStateException error) {
                wechat$disable(error);
            }
        }
        return delta;
    }

    @Inject(method = "func_73869_a(CI)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void wechat$key(char typedChar, int key, CallbackInfo ci) {
        if (ChatInput.interceptKey(this, typedChar, key)) {
            ci.cancel();
            return;
        }
        if (wechat$disabled || (key != 1 && key != 15)) {
            return;
        }
        try {
            long now = System.nanoTime() / 1000000L;
            ChatBridge bridge = ChatBridge.forScreen(this);
            ChatCompletionCore state = wechat$state();
            bridge.sync(this, state, now);
            if (!state.isActive()) {
                return;
            }
            if (!state.candidates().isEmpty()) {
                if (key == 15) {
                    if (state.waitingForMatches()) {
                        bridge.send(this, state.request(now, true));
                    } else {
                        bridge.apply(this, state.accept(now, bridge.isShiftDown()));
                    }
                } else {
                    state.dismiss();
                }
                ci.cancel();
            } else if (key == 15 && !state.completingEmoji()) {
                bridge.send(this, state.request(now, true));
                ci.cancel();
            }
        } catch (IllegalStateException error) {
            wechat$disable(error);
        }
    }

    @Unique
    private void wechat$disable(IllegalStateException error) {
        wechat$disabled = true;
        Logger.getLogger("WEChatSuggestions").log(Level.WARNING, "Chat suggestions disabled for this screen", error);
    }
}
