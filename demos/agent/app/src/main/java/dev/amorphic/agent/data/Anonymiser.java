package dev.amorphic.agent.data;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Replaces a customer's details in what they wrote with placeholders ({@code [name-1]}, {@code [email-1]}), and keeps
 * what each stands for, so the reply can be addressed to them afterwards. Order references stay, since the shop needs
 * them and they name nobody.
 *
 * <p>It works from patterns, so it finds what is written in a usual way and misses what isn't. A name is found where
 * people put theirs, at the end of the message, or after a title. A card number is found as one run of digits or with
 * hyphens; one written with spaces is missed (the plan's panel 7).
 */
public final class Anonymiser {

    /** What is removed, in the order it is looked for: an address is whole before a name is looked for in it. */
    public enum Detail {
        EMAIL(Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+")),
        CARD(Pattern.compile("(?<![\\w-])(?:\\d{13,19}|\\d{4}(?:-\\d{4}){3})(?![\\w-])")),
        PHONE(Pattern.compile("(?<![\\d+])(?<!\\d )(?:\\+44 ?|0)\\d(?: ?\\d){8,9}(?! ?\\d)")),
        ADDRESS(Pattern.compile("(?:\\b(?:Flat|Unit) \\w+,\\s)?\\b(?:\\d+\\w?,?\\s)?(?:[A-Z][\\w']+\\s){1,3}"
                + "(?:Street|Road|Row|Lane|View|Avenue|Close|Drive|Terrace|Place|Crescent|Court|Way|Gardens)\\b"
                + "(?:,\\s[A-Z][a-z]+)?(?:,?\\s[A-Z]{1,2}\\d[A-Z\\d]?\\s?\\d[A-Z]{2}\\b)?")),
        NAME(null);

        private final Pattern pattern;

        Detail(Pattern pattern) {
            this.pattern = pattern;
        }

        String word() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * @param text    the message with placeholders
     * @param details what each placeholder stands for; never to be sent to a model
     * @param removed how many different details of each kind were replaced
     */
    public record Anonymised(String text, Map<String, String> details, Map<Detail, Integer> removed) {}

    private static final String WORD = "[A-Z][a-z]+(?:[A-Z][a-z]+)?(?:['-][A-Z][a-z]+)*";
    private static final String INITIAL = "[A-Z]\\.?";
    private static final String TITLE = "(?:Mr|Mrs|Ms|Miss|Dr)\\.?";
    private static final String AND = "(?:and|&)";

    /** A title and the name after it, wherever it is: "Mr &amp; Mrs Lowe", "Dr R. Venkataraman". */
    private static final Pattern TITLED = Pattern.compile("\\b" + TITLE + "(?:\\s" + AND + "\\s" + TITLE + ")?\\s(?:"
            + INITIAL + "\\s)*" + WORD + "(?:\\s" + WORD + ")?");

    /** The last words of a message, when they read as a name: "Priya Nair", "P. Lennox", "Jon and Ama". */
    private static final Pattern SIGNED = Pattern.compile("(?<=[.!?,:;)\\]]\\s{1,2}|\\n|[Tt]hanks\\s|[Rr]egards\\s)((?:"
            + INITIAL + "\\s)*" + WORD + "(?:\\s(?:" + AND + "\\s)?(?:" + WORD + "|" + INITIAL + "(?=\\s|$)))*)[.!]?\\s*$");

    /** Words that end a message with a capital and are nobody's name. */
    private static final Pattern NOBODY = Pattern.compile("(?:Thanks|Thank|Please|Refund|Regards|Cheers|Help|Sorry|Yours"
            + "|January|February|March|April|May|June|July|August|September|October|November|December"
            + "|Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday|Christmas)\\b.*", Pattern.DOTALL);

    public Anonymised anonymise(String message) {
        Work work = new Work(message);
        for (Detail detail : Detail.values()) {
            if (detail.pattern != null) {
                work.replace(detail, detail.pattern, 0);
            }
        }
        work.replace(Detail.NAME, TITLED, 0);
        work.replace(Detail.NAME, SIGNED, 1);
        return new Anonymised(work.text, work.details, work.removed);
    }

    private static final class Work {
        private String text;
        private final Map<String, String> details = new LinkedHashMap<>();
        private final Map<Detail, Integer> removed = new EnumMap<>(Detail.class);

        Work(String text) {
            this.text = text;
            List.of(Detail.values()).forEach(d -> removed.put(d, 0));
        }

        /** Replaces {@code group} of every match; the same words always get the same placeholder. */
        void replace(Detail detail, Pattern pattern, int group) {
            Matcher m = pattern.matcher(text);
            StringBuilder out = new StringBuilder();
            int at = 0;
            while (m.find()) {
                String found = m.group(group);
                if (detail == Detail.NAME && NOBODY.matcher(found).matches()) {
                    continue;
                }
                out.append(text, at, m.start(group)).append(placeholder(detail, found));
                at = m.end(group);
            }
            text = out.append(text.substring(at)).toString();
        }

        private String placeholder(Detail detail, String found) {
            String value = found.replaceAll("\\s+", " ");
            return details.entrySet().stream()
                    .filter(e -> e.getValue().equals(value) && e.getKey().startsWith("[" + detail.word() + "-"))
                    .map(Map.Entry::getKey).findFirst().orElseGet(() -> {
                        String name = "[" + detail.word() + "-" + removed.merge(detail, 1, Integer::sum) + "]";
                        details.put(name, value);
                        return name;
                    });
        }
    }
}
