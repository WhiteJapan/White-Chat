package dev.whitejpn.wechat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class ChatCompletionCore {
    private static final long MIN_INTERVAL_MS = 75;
    private static final long TIMEOUT_MS = 3000;
    static final int VISIBLE_ROWS = 10;
    private static final int MAX_CANDIDATES = 4096;
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_:/\\[\\]=.,!%#|+\\-]+");
    private static final Pattern CLIPBOARD_COMMAND = Pattern.compile("//(?:copy|cut|paste)\\s+.*");

    private Query current;
    private Query pending;
    private long sentAt;
    private boolean sentBefore;
    private boolean requested;
    private boolean dismissed;
    private List<String> candidates = Collections.emptyList();
    private List<String> cachedCandidates = Collections.emptyList();
    private boolean waitingForMatches;
    private int selected;
    private int firstVisible;
    private Replacement applied;
    private boolean advanceOnTab;

    public void update(String text, int cursor, long now) {
        if (applied != null && applied.cursor == cursor && applied.text.equals(text)) {
            return;
        }
        Query next = Query.parse(text, cursor);
        if (applied == null && same(current, next)) {
            return;
        }
        boolean sameArgument = Query.sameArgument(current, next);
        applied = null;
        current = next;
        requested = false;
        dismissed = false;
        advanceOnTab = false;
        if (!sameArgument) {
            clear();
            return;
        }
        List<String> matching = new ArrayList<>();
        for (String candidate : cachedCandidates) {
            if (candidate.toLowerCase(Locale.ROOT).startsWith(next.prefix)) {
                matching.add(candidate);
            }
        }
        waitingForMatches = matching.isEmpty() && !candidates.isEmpty();
        if (!waitingForMatches) {
            show(matching);
        }
    }

    public String request(long now, boolean immediate) {
        if (pending != null) {
            if (now - sentAt < TIMEOUT_MS) {
                return null;
            }
            if (same(pending, current) && waitingForMatches) {
                clear();
            }
            pending = null;
        }
        if (immediate) {
            dismissed = false;
        }
        if (current == null || applied != null || dismissed || (requested && !immediate)
                || (sentBefore && now - sentAt < MIN_INTERVAL_MS)) {
            return null;
        }
        requested = true;
        pending = current;
        sentAt = now;
        sentBefore = true;
        return current.text.substring(0, current.cursor);
    }

    public boolean receive(String[] values) {
        Query replyFor = pending;
        pending = null;
        if (replyFor == null) {
            return false;
        }
        if (dismissed || applied != null || !same(replyFor, current)) {
            return true;
        }
        List<String> matches = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String value : values) {
            if (matches.size() == MAX_CANDIDATES) {
                break;
            }
            if (value != null && current.start == 0) {
                if (!value.startsWith("/")) {
                    continue;
                }
                value = (current.text.startsWith("//") ? "//" : "/") + value.replaceFirst("^/+", "");
            }
            if (value != null && value.length() > 0 && value.length() <= 100
                    && value.toLowerCase(Locale.ROOT).startsWith(current.prefix)
                    && TOKEN.matcher(value).matches() && seen.add(value)) {
                matches.add(value);
            }
        }
        cachedCandidates = matches;
        waitingForMatches = false;
        show(matches);
        return true;
    }

    public boolean isActive() {
        return current != null;
    }

    public List<String> candidates() {
        return candidates;
    }

    public boolean waitingForMatches() {
        return waitingForMatches;
    }

    public int selected() {
        return selected;
    }

    public void move(int offset) {
        select(Math.floorMod(selected + offset, candidates.size()));
    }

    public void select(int index) {
        selected = index;
        firstVisible = Math.max(selected - VISIBLE_ROWS + 1, Math.min(firstVisible, selected));
        advanceOnTab = false;
    }

    public int firstVisible() {
        return firstVisible;
    }

    public void scroll(int offset) {
        firstVisible = Math.max(0, Math.min(firstVisible + offset, candidates.size() - VISIBLE_ROWS));
    }

    public String inlineSuffix() {
        if (candidates.isEmpty() || waitingForMatches || applied != null || current.cursor != current.text.length()) {
            return "";
        }
        String candidate = candidates.get(selected);
        return candidate.substring(current.cursor - current.start);
    }

    public String textBeforeArgument() {
        return current == null ? "" : current.text.substring(0, current.start);
    }

    public void dismiss() {
        if (applied != null) {
            current = Query.parse(applied.text, applied.cursor);
            applied = null;
        }
        dismissed = true;
        clear();
    }

    public Replacement accept(long now, boolean backwards) {
        if (candidates.isEmpty() || waitingForMatches) {
            return null;
        }
        if (advanceOnTab || (backwards && applied == null && selected == 0)) {
            move(backwards ? -1 : 1);
        }
        String match = candidates.get(selected);
        int cursor = current.start + match.length();
        String suffix = current.text.substring(current.end);
        if ((current.start == 0 || match.startsWith("-")) && suffix.isEmpty()) {
            suffix = " ";
            cursor++;
        }
        String text = current.text.substring(0, current.start) + match + suffix;
        if (text.length() > 100) {
            return null;
        }
        Replacement replacement = new Replacement(text, cursor);
        boolean startsMask = cursor == text.length() && match.matches("-[a-z]*m[a-z]*")
                && CLIPBOARD_COMMAND.matcher(text.toLowerCase(Locale.ROOT)).matches();
        if (candidates.size() > 1 && !startsMask) {
            applied = replacement;
            advanceOnTab = true;
            return replacement;
        }
        update(text, cursor, now);
        // A namespace is an intermediate result. Let the next request fetch its blocks.
        if (!match.endsWith(":") && !match.startsWith("/") && !match.startsWith("-")) {
            dismiss();
        }
        return replacement;
    }

    private void clear() {
        cachedCandidates = Collections.emptyList();
        waitingForMatches = false;
        candidates = Collections.emptyList();
        selected = 0;
        firstVisible = 0;
        advanceOnTab = false;
    }

    private void show(List<String> matches) {
        String choice = candidates.isEmpty() ? null : candidates.get(selected);
        String anchor = candidates.isEmpty() ? null : candidates.get(firstVisible);
        candidates = matches;
        selected = Math.max(0, matches.indexOf(choice));
        firstVisible = Math.min(Math.max(0, matches.indexOf(anchor)), Math.max(0, matches.size() - VISIBLE_ROWS));
    }

    private static boolean same(Query left, Query right) {
        return left == null ? right == null : right != null && left.cursor == right.cursor && left.text.equals(right.text);
    }

    public static final class Replacement {
        public final String text;
        public final int cursor;

        private Replacement(String text, int cursor) {
            this.text = text;
            this.cursor = cursor;
        }
    }

    private static final class Query {
        private final String text;
        private final String prefix;
        private final int cursor;
        private final int start;
        private final int end;

        private Query(String text, int cursor, int start, int end) {
            this.text = text;
            this.prefix = text.substring(start, cursor).toLowerCase(Locale.ROOT);
            this.cursor = cursor;
            this.start = start;
            this.end = end;
        }

        private static boolean sameArgument(Query previous, Query next) {
            return previous != null && next != null && previous.start == next.start
                    && previous.text.regionMatches(0, next.text, 0, next.start)
                    && previous.text.startsWith("//") == next.text.startsWith("//");
        }

        private static Query parse(String text, int cursor) {
            if (!text.startsWith("/") || cursor < 1 || cursor > text.length()
                    || (text.startsWith("//") && cursor < 2)) {
                return null;
            }
            int start = cursor;
            while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
                start--;
            }
            int end = cursor;
            while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
                end++;
            }
            return new Query(text, cursor, start, end);
        }
    }
}
