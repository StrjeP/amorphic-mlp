package dev.amorphic.agent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/** The shop's returns policy, {@code policy.md}: numbered clauses, one to a line. */
public final class Policy {

    private final List<String> lines;

    public Policy(Path file) {
        try {
            this.lines = Files.readAllLines(file);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read the policy " + file, e);
        }
    }

    /** Every clause, in order, each with its number first. */
    public List<String> clauses() {
        return lines.stream().filter(l -> l.matches("\\d+\\. .*")).toList();
    }

    /** The clause as the policy has it, its number first. */
    public Optional<String> clause(int number) {
        return lines.stream().filter(l -> l.startsWith(number + ". ")).findFirst();
    }
}
