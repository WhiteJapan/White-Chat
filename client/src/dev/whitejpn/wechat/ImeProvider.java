package dev.whitejpn.wechat;

/** Exactly one IME provider may own the input path. */
enum ImeProvider {
    WHITECHAT, TOM, LWJGL3IFY, NONE;

    boolean whiteChat() { return this == WHITECHAT; }
    boolean suppressTom() { return this != TOM; }
    // WhiteChat and TOM use their own native Windows IME bridges.
    boolean suppressSdl() { return this != LWJGL3IFY; }

    boolean available(boolean tom, boolean sdl) {
        return this != TOM && this != LWJGL3IFY || this == TOM && tom || this == LWJGL3IFY && sdl;
    }

    static ImeProvider resolve(String value, boolean legacyWhiteChat, boolean legacySuppressTom,
                               boolean legacySuppressSdl, boolean tom, boolean sdl) {
        ImeProvider choice;
        try { choice = valueOf(value); }
        catch (IllegalArgumentException | NullPointerException invalid) {
            choice = legacyWhiteChat ? WHITECHAT : tom && !legacySuppressTom ? TOM
                    : sdl && !legacySuppressSdl ? LWJGL3IFY : NONE;
        }
        // Do not silently turn on another IME if a selected optional mod is removed.
        return choice.available(tom, sdl) ? choice : NONE;
    }
}
