package dev.amorphic.pipeline.steps;

import java.util.ArrayList;
import java.util.List;

/** One row of a dataset as it goes through a pass: its values and the columns they are under. */
record Row(List<String> columns, List<String> values) {

    String get(String column) {
        int i = columns.indexOf(column);
        if (i < 0) {
            throw new IllegalArgumentException("no column '" + column + "' in " + columns);
        }
        return values.get(i);
    }

    /** This row with one more column, at the end. */
    Row with(List<String> columns, String value) {
        List<String> v = new ArrayList<>(values);
        v.add(value);
        return new Row(columns, v);
    }
}
