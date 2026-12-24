package dev.amorphic.lens;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.IntNode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * How one detail is worked out from what is recorded. This is the whole list, kept short so that a person can read any
 * lens and know what it does. A rule is added here when a lens needs it.
 */
sealed interface Rule {

    Path from();

    /** What the rule makes of {@code item}, on the day it is asked. */
    Detail apply(Item item, LocalDate today);

    /**
     * {@code copy}: as it is recorded. Only one value, or a list of them: a group of details is refused, since one added
     * to the group later would be shown without anybody having agreed to it.
     */
    record Copy(Path from) implements Rule {
        @Override
        public Detail apply(Item item, LocalDate today) {
            JsonNode found = item.at(from);
            if (found.isMissingNode()) {
                return Detail.NOT_RECORDED;
            }
            boolean simple = found.isValueNode();
            if (found.isArray()) {
                simple = true;
                for (JsonNode one : found) {
                    simple &= one.isValueNode() && !one.isNull();
                }
            }
            return simple ? shown(found, item, from)
                    : new Detail.NotShown("what is recorded isn't one value, or a list of them");
        }
    }

    /** {@code years-since}: how many whole years ago a recorded date was. */
    record YearsSince(Path from) implements Rule {
        @Override
        public Detail apply(Item item, LocalDate today) {
            JsonNode found = item.at(from);
            if (found.isMissingNode()) {
                return Detail.NOT_RECORDED;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(found.asText());
            } catch (DateTimeParseException e) {
                return new Detail.NotShown("what is recorded isn't a date");
            }
            return date.isAfter(today) ? new Detail.NotShown("the date recorded hasn't come yet")
                    : shown(IntNode.valueOf(Math.toIntExact(ChronoUnit.YEARS.between(date, today))), item, from);
        }
    }

    private static Detail shown(JsonNode value, Item item, Path from) {
        return new Detail.Shown(value, item.aspects().get(from.aspect()).at());
    }

    /** Reads a rule as a lens writes it: {@code { copy: blood.group }}. */
    static Rule parse(Map<String, String> written) {
        if (written == null || written.size() != 1) {
            throw new IllegalArgumentException("a detail has exactly one rule, not " + written);
        }
        Map.Entry<String, String> only = written.entrySet().iterator().next();
        return switch (only.getKey()) {
            case "copy" -> new Copy(new Path(only.getValue()));
            case "years-since" -> new YearsSince(new Path(only.getValue()));
            default -> throw new IllegalArgumentException("there is no rule called '" + only.getKey()
                    + "': the rules are copy and years-since");
        };
    }
}
