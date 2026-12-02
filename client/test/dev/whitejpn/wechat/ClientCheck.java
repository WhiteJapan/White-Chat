package dev.whitejpn.wechat;

public final class ClientCheck {
    public static void main(String[] args) {
        ChatCompletionCore state = new ChatCompletionCore();
        state.update("hello", 5, 0);
        assert state.request(500, true) == null;
        state.update("//set bla", 9, 600);
        assert state.request(600, false).equals("//set bla");

        state.update("//set black", 11, 800);
        assert state.request(1000, false) == null;
        assert state.receive(new String[] {"blackstone"});
        assert state.candidates().isEmpty();
        assert state.request(1025, false).equals("//set black");
        assert state.receive(new String[] {"WhiteJPN", "black_concrete", "black_wool", "black_wool"});
        assert state.candidates().size() == 2;
        state.move(1);
        ChatCompletionCore.Replacement wool = state.accept(1050, false);
        assert wool.text.equals("//set black_wool") && wool.cursor == 16;
        state.update(wool.text, wool.cursor, 1060);
        assert state.request(1500, false) == null;
        ChatCompletionCore.Replacement concrete = state.accept(1501, false);
        assert concrete.text.equals("//set black_concrete");
        state.update(concrete.text, concrete.cursor, 1502);
        assert state.accept(1503, true).text.equals("//set black_wool");

        String replace = "//replace blxack stone";
        state.update(replace, 12, 1600);
        assert state.request(1800, false).equals("//replace bl");
        assert state.receive(new String[] {"black_wool"});
        assert state.accept(1801, false).text.equals("//replace black_wool stone");

        state.update("//paste -am !birch_slab[type=", 29, 1900);
        assert state.request(2150, false).equals("//paste -am !birch_slab[type=");
        assert state.receive(new String[] {"!birch_slab[type=top]", "!birch_slab[type=bottom]"});
        state.dismiss();
        assert state.candidates().isEmpty();

        state.update("//set h10", 9, 2600);
        assert state.request(2800, false).equals("//set h10");
        assert state.receive(new String[] {"h10bm:"});
        ChatCompletionCore.Replacement namespace = state.accept(2801, false);
        assert namespace.text.equals("//set h10bm:");
        assert state.request(3050, false).equals("//set h10bm:");

        ChatCompletionCore syntax = new ChatCompletionCore();
        syntax.update("//se", 4, 0);
        assert syntax.request(175, false).equals("//se");
        assert syntax.receive(new String[] {"/set"});
        assert syntax.accept(176, false).text.equals("//set ");
        syntax.update("//paste -", 9, 250);
        assert syntax.request(425, false).equals("//paste -");
        assert syntax.receive(new String[] {"-e", "-m"});
        ChatCompletionCore.Replacement mask = syntax.accept(426, true);
        assert mask.text.equals("//paste -m ");
        syntax.update(mask.text, mask.cursor, 430);
        assert syntax.request(510, false).equals("//paste -m ");
        assert syntax.receive(new String[] {"#existing", "oak_log", "birch_log"});
        assert syntax.candidates().contains("birch_log");
        syntax.update("//paste -m black", 16, 500);
        assert syntax.request(675, false).equals("//paste -m black");

        MockScreen screen = new MockScreen();
        ChatCompletionCore bridged = new ChatCompletionCore();
        ChatBridge bridge = ChatBridge.forScreen(screen);
        bridge.sync(screen, bridged, 0);
        bridge.send(screen, bridged.request(175, false));
        assert screen.received.equals("//set black~wechat");
        assert bridged.receive(new String[] {"black_concrete", "black_wool"});
        bridge.draw(screen, bridged);
        assert screen.field_146289_q.rows == 3;
        assert bridge.candidateAt(screen, bridged, 40, 199) == 0;
        assert bridge.candidateAt(screen, bridged, 40, 212) == 1;
        assert bridge.candidateAt(screen, bridged, 2, 212) == -1;
        bridge.apply(screen, bridged.accept(220, bridge.isShiftDown()));
        assert screen.field_146415_a.text.equals("//set black_concrete");
        assert screen.field_146415_a.cursor == 20;
        bridge.sync(screen, bridged, 230);
        bridge.apply(screen, bridged.accept(240, false));
        assert screen.field_146415_a.text.equals("//set black_wool");
        bridged.dismiss();
        bridge.sync(screen, bridged, 250);
        assert bridged.candidates().isEmpty() && bridged.request(500, false) == null;

        ChatCompletionCore singleSlash = new ChatCompletionCore();
        singleSlash.update("/gam", 4, 0);
        assert singleSlash.request(175, false).equals("/gam");
        assert singleSlash.receive(new String[] {"/gamemode", "/gamerule"});
        assert singleSlash.inlineSuffix().equals("emode");
        assert singleSlash.accept(176, false).text.equals("/gamemode ");

        ChatCompletionCore scroll = new ChatCompletionCore();
        scroll.update("/give player it", 15, 0);
        assert scroll.request(175, false).equals("/give player it");
        assert scroll.receive(new String[] {"it1", "it2", "it3", "it4", "it5", "it6", "it7", "it8", "it9", "it10", "it11", "it12"});
        assert scroll.candidates().size() == 12;
        scroll.scroll(2);
        assert scroll.firstVisible() == 2;
        scroll.select(11);
        assert scroll.accept(180, false).text.equals("/give player it12");
        scroll.move(1);
        assert scroll.selected() == 0 && scroll.firstVisible() == 0;
        checkStableSuggestions();
        checkSlabSuggestions();
        System.out.println("Client completion and GUI bridge checks passed.");
    }

    private static void checkSlabSuggestions() {
        ChatCompletionCore state = new ChatCompletionCore();
        state.update("//set stone_slab", 16, 0);
        assert state.request(0, false).equals("//set stone_slab");
        state.receive(new String[] {"stone_slab", "stone_slab[type=bottom]", "stone_slab[type=top]"});
        state.update("//set stone_slab[type=t", 23, 30);
        assert state.candidates().equals(java.util.Collections.singletonList("stone_slab[type=top]"));
        assert state.inlineSuffix().equals("op]");
        assert state.request(74, false) == null;
        assert state.request(75, false).equals("//set stone_slab[type=t");
    }

    private static void checkStableSuggestions() {
        ChatCompletionCore state = new ChatCompletionCore();
        state.update("//set bla", 9, 0);
        assert state.request(175, false) != null;
        assert state.receive(new String[] {"black_concrete", "black_wool", "blank_panel"});
        state.update("//set black", 11, 200);
        assert state.candidates().size() == 2;
        assert state.inlineSuffix().equals("_concrete");
        state.update("//set bla", 9, 220);
        assert state.candidates().size() == 3;
        state.update("//set blaz", 10, 225);
        assert state.waitingForMatches() && state.candidates().size() == 3;
        assert state.accept(230, false) == null && state.inlineSuffix().isEmpty();
        assert state.request(425, false).equals("//set blaz");
        state.update("//set blaze", 11, 450);
        assert state.receive(new String[] {"blazing_block"});
        assert state.waitingForMatches() && state.candidates().size() == 3;
        assert state.request(675, false).equals("//set blaze");
        assert state.receive(new String[] {"blaze_rod"});
        assert state.candidates().size() == 1 && !state.waitingForMatches();
        state.update("//set blazex", 12, 700);
        assert state.waitingForMatches();
        assert state.request(925, false).equals("//set blazex");
        assert state.receive(new String[0]);
        assert state.candidates().isEmpty();
    }

    public static final class MockScreen {
        final MockText field_146415_a = new MockText();
        final MockFont field_146289_q = new MockFont();
        final int field_146294_l = 320;
        final int field_146295_m = 240;
        String received;

        private void func_146405_a(String request, String unused) {
            received = request;
        }

        static void func_73734_a(int x, int y, int right, int bottom, int color) {
            assert x < right && y < bottom;
        }

        static boolean func_146272_n() {
            return false;
        }
    }

    public static final class MockText {
        int field_146225_q;
        String text = "//set black";
        int cursor = 11;

        String func_146179_b() { return text; }
        int func_146198_h() { return cursor; }
        void func_146180_a(String value) { text = value; }
        void func_146190_e(int value) { cursor = value; }
    }

    public static final class MockFont {
        int rows;

        int func_78256_a(String value) { return value.length() * 5; }
        String func_78269_a(String value, int width) { return value.substring(0, Math.min(width / 5, value.length())); }
        int func_78276_b(String value, int x, int y, int color) { rows++; return value.length() * 5; }
    }
}
