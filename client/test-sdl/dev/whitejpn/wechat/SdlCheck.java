package dev.whitejpn.wechat;
import org.lwjgl.sdl.*;
import org.lwjgl.system.MemoryStack;
import static org.lwjgl.sdl.SDLEvents.*;
import static org.lwjgl.sdl.SDLInit.*;
import static org.lwjgl.sdl.SDLKeycode.*;

public class SdlCheck {
 public static void main(String[] a) {
  if (!SdlImeCompat.available()) throw new AssertionError("not detected");
  if (!SDL_Init(SDL_INIT_EVENTS)) throw new AssertionError("SDL_Init");
  SDL_EventFilter previous=SDL_EventFilter.create((userdata,event)->SDL_Event.create(event).type()!=SDL_EVENT_USER);
  SDL_SetEventFilter(previous,123);
  try (MemoryStack stack=MemoryStack.stackPush()){
   SDL_Event e=SDL_Event.calloc(stack);
   e.type(SDL_EVENT_TEXT_INPUT);
   e.text().text(stack.UTF8("ABC123 //set"));
   SdlImeCompat.suppressEvents(true);
   if (SdlImeCompat.filterFailed() || !SDL_PushEvent(e)) throw new AssertionError("ASCII rejected");
   e.text().text(stack.UTF8("\u65e5\u672c\u8a9e"));
   if (SDL_PushEvent(e)) throw new AssertionError("Japanese allowed");
   e.text().text(stack.UTF8("\ud83d\ude02"));
   if (SDL_PushEvent(e)) throw new AssertionError("Emoji allowed");
   e.type(SDL_EVENT_KEY_DOWN);
   e.key().key(SDLK_A).mod((short)0);
   if (!SDL_PushEvent(e)) throw new AssertionError("Key event rejected");
   // Simulate TOM reporting an active composition; no Win32 access is needed for this state.
   TomImeCompat.suppress(false);
   TomImeCompat.noteNativeTarget(1, 1, true);
   TomImeCompat.noteComposition(1, "\u65e5");
   if (SDL_PushEvent(e)) throw new AssertionError("TOM composition leaked raw ASCII");
   e.key().mod((short) SDL_KMOD_CTRL);
   if (!SDL_PushEvent(e)) throw new AssertionError("TOM guard rejected shortcut");
   e.type(SDL_EVENT_KEY_UP);
   if (!SDL_PushEvent(e)) throw new AssertionError("TOM guard rejected key release");
   TomImeCompat.clearNativeTarget(1);
   e.type(SDL_EVENT_KEY_DOWN);
   e.key().mod((short)0);
   if (!SDL_PushEvent(e)) throw new AssertionError("TOM guard remained after detach");
   TomImeCompat.suppress(true);
   e.type(SDL_EVENT_USER);
   if (SDL_PushEvent(e)) throw new AssertionError("Old filter lost");
   SdlImeCompat.suppressEvents(false);
   e.type(SDL_EVENT_TEXT_INPUT);
   e.text().text(stack.UTF8("\u65e5\u672c\u8a9e"));
   if (!SDL_PushEvent(e)) throw new AssertionError("Restoring SDL input failed");
   System.out.println("SDL filter checks passed: Japanese, ASCII, keys, restore and previous filter.");
   SDL_Quit();
  } finally { previous.free(); }
 }
}
