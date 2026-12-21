package dev.amorphic.pipeline.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Rows of named columns, as CSV holds them: a header and rows of text. Kept plain on purpose: the demo's data is a
 * few thousand rows with no commas or quotes in any value.
 */
public record Table(List<String> columns, List<List<String>> rows) {

    public Table {
        columns = List.copyOf(columns);
        rows = rows.stream().map(List::copyOf).toList();
    }

    public int column(String name) {
        int i = columns.indexOf(name);
        if (i < 0) {
            throw new IllegalArgumentException("no column '" + name + "' in " + columns);
        }
        return i;
    }

    public int size() {
        return rows.size();
    }

    /** This table with one more column, its value for each row given by {@code value}. */
    public Table withColumn(String name, java.util.function.Function<List<String>, String> value) {
        List<String> cols = new ArrayList<>(columns);
        cols.add(name);
        List<List<String>> out = new ArrayList<>(rows.size());
        for (List<String> row : rows) {
            List<String> r = new ArrayList<>(row);
            r.add(value.apply(row));
            out.add(r);
        }
        return new Table(cols, out);
    }

    public static Table parse(String text, String where) {
        List<String> lines = text.lines().filter(l -> !l.isBlank()).toList();
        if (lines.isEmpty()) {
            throw new IllegalArgumentException(where + " is empty: it needs at least a header");
        }
        List<String> columns = List.of(lines.get(0).split(",", -1));
        List<List<String>> rows = new ArrayList<>(lines.size() - 1);
        for (String line : lines.subList(1, lines.size())) {
            rows.add(List.of(line.split(",", -1)));
        }
        return new Table(columns, rows);
    }

    public String text() {
        StringBuilder b = new StringBuilder(String.join(",", columns)).append('\n');
        rows.forEach(r -> b.append(String.join(",", r)).append('\n'));
        return b.toString();
    }

    public static Table of(List<String> columns, List<List<String>> rows) {
        return new Table(columns, rows);
    }
}
