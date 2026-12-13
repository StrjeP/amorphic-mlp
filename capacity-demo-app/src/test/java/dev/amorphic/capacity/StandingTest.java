package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import dev.amorphic.catalogue.FileCatalogue;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** A kind of change approved in advance: done without asking, checked all the same, and given up when it should be. */
class StandingTest extends Wired {

    private static final Address COPIES = Address.parse("pkg:dataset/working-copies");
    private static final LocalDate WARNED = LocalDate.of(2026, 12, 3);
    private static final String KIND = "delete-working-copies";

    private void approveAlways() {
        Proposals.Proposal p = proposals.now().orElseThrow();
        proposals.approve(p.id(), "you", p.approver(), true);
    }

    @Test
    void afterOneYesTheCopiesGoAsTheyComeOfAgeAndNobodyIsAsked() {
        nights.until(WARNED);
        approveAlways();
        uses.reserve(COPIES, "2026-12-01", "you", "still checking it");

        for (LocalDate d = nights.next(); d.isBefore(LocalDate.of(2027, 1, 24)); d = d.plusDays(1)) {
            assertThat(nights.run().met()).isTrue();
            assertThat(proposals.now()).isEmpty();
        }

        List<Proposals.Decision> done = proposals.decisions();
        assertThat(done.get(0).standing()).isFalse();
        assertThat(done).hasSizeGreaterThan(1);
        assertThat(done.subList(1, done.size())).allSatisfy(d -> {
            assertThat(d.standing()).isTrue();
            assertThat(d.by()).isEqualTo("you");
            assertThat(d.as()).isEqualTo("reporting");
            assertThat(d.made()).isEqualTo(d.promised());
        });
        assertThat(disk.item("working-copies", "2026-12-01")).as("what is reserved is left alone").isPresent();
        assertThat(deletions.find(COPIES, "2026-12-02").gone().by()).isEqualTo("you");
    }

    @Test
    void withTwoKindsApprovedInAdvanceNobodyIsAskedAgainAndEveryReportArrives() {
        List<String> asked = new ArrayList<>();
        while (nights.next().isBefore(LocalDate.of(2027, 6, 1))) {
            assertThat(nights.run().met()).isTrue();
            if (proposals.now().isPresent()) {
                asked.add(proposals.now().get().action());
                approveAlways();
            }
        }

        assertThat(asked).containsExactly(Proposals.DELETE, Proposals.MOVE);
        assertThat(disk.usage().used()).isLessThan(40_000_000);
        assertThat(standing.view().fullOn()).isNull();
        assertThat(proposals.question()).as("it fits, with less than a tenth to spare").isPresent();
    }

    @Test
    void whatIsApprovedInAdvanceIsCountedSoTheNextWarningIsRight() {
        nights.until(WARNED);
        approveAlways();
        Standing.View warned = null;
        LocalDate on = null;
        LocalDate shortOn = null;
        Nights.Night last = null;
        while (last == null || last.met()) {
            last = nights.run();
            if (shortOn == null && last.used() > 36_000_000) {
                shortOn = last.night();
            }
            if (warned == null && proposals.now().isPresent()) {
                warned = standing.view();
                on = last.night();
                assertThat(proposals.now().get().action()).isEqualTo(Proposals.MOVE);
                assertThat(proposals.now().get().fullOn()).as("moving can only help").isAfter(warned.fullOn());
            }
        }

        assertThat(warned).as("it asked for more before the disk filled").isNotNull();
        assertThat(ChronoUnit.DAYS.between(on, shortOn)).isBetween(18L, 24L);
        assertThat(ChronoUnit.DAYS.between(warned.shortOn(), shortOn)).isBetween(-3L, 3L);
        assertThat(ChronoUnit.DAYS.between(warned.fullOn(), last.night())).isBetween(-3L, 3L); // and after that it fills
    }

    @Test
    void takenBackItAsksAgain() {
        nights.until(WARNED);
        assertThatThrownBy(() -> proposals.approve(proposals.now().orElseThrow().id(), "you", "intake", true))
                .hasMessageContaining("belong to reporting");
        assertThat(standing.view().approvals()).isEmpty();
        approveAlways();

        standing.takeBack(KIND, "you", WARNED);

        assertThat(standing.view().approvals()).isEmpty();
        assertThatThrownBy(() -> standing.takeBack(KIND, "you", WARNED)).hasMessageContaining("nothing called");
        while (proposals.now().isEmpty()) {
            nights.run();
            assertThat(nights.next()).isBefore("2027-01-24");
        }
        assertThat(proposals.decisions()).hasSize(1);
    }

    @Test
    void whenTheDataNeedsSomethingElseOrHasAnotherOwnerItNoLongerHolds() throws IOException {
        nights.until(WARNED);
        Proposals.Proposal p = proposals.now().orElseThrow();
        approveAlways();
        assertThat(standing.covers(p)).isPresent();

        assertThat(standingAfter("retention: { keep: P3D }").covers(p)).isEmpty();
        assertThat(standingAfter("about: { description: Copies., owner: finance }").covers(p)).isEmpty();
        Standing.View view = standingAfter("retention: { keep: P3D }").view();
        assertThat(view.approvals()).singleElement().satisfies(h -> assertThat(h.holds()).isFalse());
        assertThat(view.enough()).isFalse();
    }

    /** The approvals as they stand once the working copies' entry has been changed. */
    private Standing standingAfter(String aspect) throws IOException {
        Path changed = Files.createTempDirectory(records, "env");
        try (Stream<Path> schemas = Files.list(env.resolve("schemas"))) {
            Files.createDirectories(changed.resolve("schemas"));
            for (Path s : schemas.toList()) {
                Files.copy(s, changed.resolve("schemas").resolve(s.getFileName()));
            }
        }
        Files.copy(env.resolve("catalogue.yaml"), changed.resolve("catalogue.yaml"));
        Files.writeString(changed.resolve("catalogue.yaml"), "\n  - entry: " + COPIES + "\n    " + aspect + "\n",
                StandardOpenOption.APPEND);
        try (FileCatalogue other = config.catalogue(changed, changed.resolve("records"))) {
            var copy = other.current();
            Holdings now = new Holdings(disk, () -> copy, records);
            return new Standing(now, governor, new Ahead(now, governor, disk, uses), records);
        }
    }

    @Test
    void undoingAMoveTakesBackItsApprovalInAdvance() {
        Proposals.Proposal p = null;
        while (p == null) {
            nights.run();
            Proposals.Proposal now = proposals.now().orElse(null);
            if (now != null && now.action().equals(Proposals.MOVE)) {
                p = now;
            } else if (now != null) {
                approveAlways();
            }
        }
        approveAlways();
        assertThat(standing.view().approvals()).hasSize(2);

        proposals.undo(p.id(), "you");

        assertThat(standing.view().approvals()).extracting(h -> h.given().id()).containsExactly(KIND);
        nights.run();
        assertThat(proposals.now().orElseThrow().action()).isEqualTo(Proposals.MOVE); // it asks
        assertThat(store.slower().usage().used()).isZero();
    }
}
