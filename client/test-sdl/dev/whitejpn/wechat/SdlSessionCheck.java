package dev.whitejpn.wechat;
import static org.lwjgl.sdl.SDLInit.*;
import static org.lwjgl.sdl.SDLVideo.*;
import static org.lwjgl.sdl.SDLKeyboard.*;

public class SdlSessionCheck {
 public static void main(String[] args) throws Exception {
  if (!SDL_Init(SDL_INIT_VIDEO)) throw new AssertionError("SDL_Init video");
  long w=SDL_CreateWindow("WhiteChat IME test",64,64,SDL_WINDOW_HIDDEN);
  if (w==0) throw new AssertionError("SDL_CreateWindow");
  try {
   long hwnd=SdlWindowAccess.hwndOf(w);
   if (hwnd==0) throw new AssertionError("Win32 HWND unavailable");
   System.out.println("SDL Win32 HWND obtained.");
   SdlSessionControl.NativeInput nativeInput=new SdlSessionControl.NativeInput();
   if (!SDL_StartTextInput(w) || !nativeInput.active(w)) throw new AssertionError("start failed");
   if (!nativeInput.apply(w,true,true) || nativeInput.active(w)) throw new AssertionError("stop failed");
   if (!nativeInput.apply(w,false,false) || nativeInput.active(w)) throw new AssertionError("unexpected restart");
   if (!nativeInput.apply(w,false,true) || !nativeInput.active(w)) throw new AssertionError("restore failed");
   if (!nativeInput.apply(w,true,true) || nativeInput.active(w)) throw new AssertionError("repeat stop failed");
   System.out.println("SDL native session checks passed: stop, inactive restore, restart, repeat stop.");
  } finally {
   SDL_StopTextInput(w);
   SDL_DestroyWindow(w);
   SDL_Quit();
  }
 }
}
