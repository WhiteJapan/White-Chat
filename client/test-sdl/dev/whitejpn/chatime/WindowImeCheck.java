package dev.whitejpn.chatime;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;
import java.util.concurrent.*;
import java.util.ArrayList;
import java.util.List;
import static org.lwjgl.sdl.SDLInit.*;
import static org.lwjgl.sdl.SDLVideo.*;
import static org.lwjgl.sdl.SDLProperties.*;
import static org.lwjgl.sdl.SDLKeyboard.*;
import static org.lwjgl.sdl.SDLEvents.*;

public final class WindowImeCheck {
    public interface User extends StdCallLibrary {
        WindowIme.Word SendMessageW(Pointer hwnd, int message, WindowIme.Word w, WindowIme.Word l);
    }

    public static void main(String[] args) throws Exception {
        if (!SDL_Init(SDL_INIT_VIDEO)) throw new AssertionError("SDL_Init");
        long w = SDL_CreateWindow("WhiteChat native IME check", 160, 100, SDL_WINDOW_HIDDEN);
        if (w == 0) throw new AssertionError("SDL_CreateWindow");
        long hwnd = SDL_GetPointerProperty(SDL_GetWindowProperties(w), SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0);
        if (hwnd == 0) throw new AssertionError("HWND");
        Thread owner = Thread.currentThread();
        BlockingQueue<FutureTask<?>> tasks = new LinkedBlockingQueue<>();
        WindowIme.WindowAccess access = new WindowIme.WindowAccess() {
            public long hwnd() {
                if (Thread.currentThread() != owner) throw new AssertionError("Wrong HWND thread");
                return hwnd;
            }
            public <T> T run(Callable<T> op) {
                FutureTask<T> task = new FutureTask<>(op);
                tasks.add(task);
                try { return task.get(10, TimeUnit.SECONDS); }
                catch (Exception failure) { throw new IllegalStateException(failure); }
            }
        };
        FutureTask<Void> game = new FutureTask<>(() -> {
            Thread gameThread = Thread.currentThread();
            List<String> committed = new ArrayList<>();
            WindowIme ime = new WindowIme(text -> {
                if (Thread.currentThread() != gameThread) throw new AssertionError("Commit on window thread");
                committed.add(text);
            }, access, true);
            try {
                if (!ime.attach()) throw new AssertionError("attach");
                ime.position(20, 30, 20, 45, 160, 100);
                access.run(() -> {
                    if (SDL_TextInputActive(w)) throw new AssertionError("SDL unexpectedly activated");
                    User user = Native.load("user32", User.class);
                    user.SendMessageW(new Pointer(hwnd), 0x010D, new WindowIme.Word(), new WindowIme.Word());
                    return null;
                });
                if (!ime.isComposing()) throw new AssertionError("composition did not start");
                access.run(() -> {
                    User user = Native.load("user32", User.class);
                    user.SendMessageW(new Pointer(hwnd), 0x0286, new WindowIme.Word(0x65e5), new WindowIme.Word());
                    user.SendMessageW(new Pointer(hwnd), 0x010E, new WindowIme.Word(), new WindowIme.Word());
                    return null;
                });
                if (!committed.isEmpty()) throw new AssertionError("Commit was not queued");
                ime.drainCommits();
                if (committed.size() != 1 || !committed.get(0).equals("\u65e5")) throw new AssertionError("Missing or duplicated commit: " + committed);
                if (ime.isComposing()) throw new AssertionError("Composition remained active");
                ime.detach();
                if (WindowIme.nativeSdlReady()) throw new AssertionError("Native hook remains active");
                if (!ime.attach()) throw new AssertionError("reattach");
                ime.detach();
                access.run(() -> {
                    if (!SDL_StartTextInput(w) || !SDL_TextInputActive(w)) throw new AssertionError("SDL did not recover");
                    SDL_StopTextInput(w);
                    return null;
                });
                System.out.println("Native WindowIme checks passed: owner thread, composition, queued Unicode commit, detach/reattach, SDL restore.");
            } finally {
                ime.detach();
            }
            return null;
        });
        new Thread(game, "WhiteChat test client").start();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(25);
            while (!game.isDone() && System.nanoTime() < deadline) {
                FutureTask<?> task = tasks.poll(10, TimeUnit.MILLISECONDS);
                if (task != null) task.run();
                SDL_PumpEvents();
            }
            game.get(1, TimeUnit.SECONDS);
        } finally {
            SDL_DestroyWindow(w);
            SDL_Quit();
        }
    }
}
