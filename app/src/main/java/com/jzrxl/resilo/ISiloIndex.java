package com.jzrxl.resilo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds headings in plain document text, so that a table of contents can be offered
 * for documents that do not carry one (iSilo keeps its index in link data).
 */
public final class ISiloIndex {

    public static final class Entry {
        public final int offset;
        public final String title;
        public final int level;
        public Entry(int offset, String title, int level) {
            this.offset = offset;
            this.title = title;
            this.level = level;
        }
    }

    private static final String ONES =
            "ONE|TWO|THREE|FOUR|FIVE|SIX|SEVEN|EIGHT|NINE|TEN|ELEVEN|TWELVE|THIRTEEN|FOURTEEN|FIFTEEN|"
                    + "SIXTEEN|SEVENTEEN|EIGHTEEN|NINETEEN";
    private static final String TENS = "TWENTY|THIRTY|FORTY|FIFTY|SIXTY|SEVENTY|EIGHTY|NINETY";
    private static final String ORD = "(?:(?:" + TENS + ")(?:[- ](?:" + ONES + "))?|" + ONES
            + "|\\d{1,3})";

    private static final Pattern MSG = Pattern.compile(
            "(?m)^(MESSAGE|CHAPTER|Message|Chapter|SECTION|PART) (" + ORD
                    + ")[ \\t\\u00a0]*\\n+([^\\n]{3,110})\\n");
    private static final Pattern BIBLE = Pattern.compile(
            "(?m)^([^\\n]{2,40})\\nChapter (\\d{1,3}) of (\\d{1,3})\\n");
    private static final Pattern PSALM = Pattern.compile("(?m)^Psalm (\\d{1,3})\\nVerses\\n");
    private static final Pattern SINGLE = Pattern.compile(
            "(?m)^(Obadiah|Philemon|Second John|Third John|Jude)\\nVerses\\n");
    private static final Pattern BOOK2 = Pattern.compile(
            "(?m)^Next\\n([^\\n]{3,90})\\nCONTENTS\\n");
    private static final Pattern BOOK = Pattern.compile(
            "(?m)^(Life-Study of [^\\n]{2,60})\\n(?:Witness Lee|Watchman Nee)\\n");

    private ISiloIndex() {
    }

    /** Scans one piece of text. Offsets in the result are relative to the piece. */
    public static void scan(String text, List<Entry> out) {
        if (text.length() < 20) return;
        Matcher m = BOOK.matcher(text);
        while (m.find()) out.add(new Entry(m.start(), m.group(1).trim(), 0));
        m = BOOK2.matcher(text);
        while (m.find()) out.add(new Entry(m.start(1), m.group(1).trim(), 0));
        m = BIBLE.matcher(text);
        while (m.find()) {
            String name = m.group(1).trim();
            if (name.indexOf('.') >= 0 || name.length() > 30) continue;
            int n = Integer.parseInt(m.group(2));
            out.add(new Entry(m.start(), n == 1 ? name : name + " " + n, n == 1 ? 0 : 1));
        }
        m = PSALM.matcher(text);
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            out.add(new Entry(m.start(), n == 1 ? "Psalms" : "Psalms " + n, n == 1 ? 0 : 1));
        }
        m = SINGLE.matcher(text);
        while (m.find()) out.add(new Entry(m.start(), m.group(1), 0));
        m = MSG.matcher(text);
        while (m.find()) {
            String kind = cap(m.group(1));
            String num = cap(m.group(2));
            String title = m.group(3).trim();
            if (title.startsWith("Scripture Reading")) title = "";
            String label = kind + " " + num;
            if (!title.isEmpty()) label += ": " + (isUpper(title) ? titleCase(title) : title);
            out.add(new Entry(m.start(), label, 1));
        }
    }

    private static boolean isUpper(String s) {
        int up = 0, lo = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isUpperCase(c)) up++;
            else if (Character.isLowerCase(c)) lo++;
        }
        return up > 0 && lo == 0;
    }

    private static String cap(String s) {
        if (s.isEmpty() || Character.isDigit(s.charAt(0))) return s;
        return titleCase(s);
    }

    private static final String SMALL = " a an and as at but by for in into of on or the to with ";

    static String titleCase(String s) {
        StringBuilder sb = new StringBuilder();
        String[] words = s.toLowerCase(Locale.US).split(" ");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (w.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            boolean small = i > 0 && SMALL.contains(" " + w + " ");
            if (small) {
                sb.append(w);
            } else {
                int k = 0;
                while (k < w.length() && !Character.isLetter(w.charAt(k))) k++;
                if (k < w.length()) {
                    sb.append(w, 0, k).append(Character.toUpperCase(w.charAt(k))).append(w.substring(k + 1));
                } else {
                    sb.append(w);
                }
            }
        }
        return sb.toString();
    }
}
