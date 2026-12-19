package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.whitejpn.wechat.SdlWindowAccess;
import dev.whitejpn.wechat.TomImeCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional TOM 1.8.31 bridge; vanilla LWJGL2 paths are untouched. */
@Pseudo
@Mixin(targets = "com.trainop.management.ime.client.WindowsTextIme", remap = false)
public abstract class TomSdlWindowMixin {
    @Inject(method = "window()J", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void whitechat$actualHwnd(CallbackInfoReturnable<Long> ci) {
        if (SdlWindowAccess.available()) ci.setReturnValue(SdlWindowAccess.hwnd());
    }

    @WrapOperation(method = "update(ILjava/awt/Rectangle;)Z", at = @At(value = "INVOKE",
            target = "Lcom/trainop/management/ime/client/WindowsTextIme;updateNative(JIIII)Z"),
            require = 0, remap = false)
    private boolean whitechat$updateOnOwnerThread(long hwnd, int target, int x, int y, int h, Operation<Boolean> call) {
        if (!SdlWindowAccess.available()) return call.call(hwnd, target, x, y, h);
        return SdlWindowAccess.onWindowThread(() -> {
            boolean result = call.call(hwnd, target, x, y, h);
            TomImeCompat.noteNativeTarget(hwnd, target, result);
            return result;
        }, false);
    }

    @WrapOperation(method = "release()V", at = @At(value = "INVOKE",
            target = "Lcom/trainop/management/ime/client/WindowsTextIme;releaseNative(J)V"),
            require = 0, remap = false)
    private void whitechat$releaseOnOwnerThread(long hwnd, Operation<Void> call) {
        if (!SdlWindowAccess.available()) call.call(hwnd);
        else SdlWindowAccess.onWindowThread(() -> {
            TomImeCompat.clearNativeTarget(hwnd);
            return call.call(hwnd);
        }, null);
    }

    @WrapOperation(method = {"composition()Ljava/lang/String;", "nextCommit()Ljava/lang/String;"},
            at = @At(value = "INVOKE", target = "Lcom/trainop/management/ime/client/WindowsTextIme;readNative(JIZ)Ljava/lang/String;"),
            require = 0, remap = false)
    private String whitechat$readOnOwnerThread(long hwnd, int target, boolean compose, Operation<String> call) {
        if (!SdlWindowAccess.available()) return call.call(hwnd, target, compose);
        return SdlWindowAccess.onWindowThread(() -> {
            String text = call.call(hwnd, target, compose);
            if (compose) TomImeCompat.noteComposition(hwnd, text);
            else if (text != null && !text.isEmpty()) TomImeCompat.noteComposition(hwnd, null);
            return text;
        }, null);
    }
}
