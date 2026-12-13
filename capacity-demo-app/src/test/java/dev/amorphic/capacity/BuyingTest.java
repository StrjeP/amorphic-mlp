package dev.amorphic.capacity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** When the specifications allow no more: ask about what nobody has described, then buy storage, last of all (slice 5). */
class BuyingTest extends Wired {

    private static final Address EXPORTS = Address.parse("pkg:dataset/exports-old");

    /** Runs nights, approving in advance whatever is proposed, until there is something to ask. */
    private Proposals.Question asked() {
        while (proposals.question().isEmpty()) {
            assertThat(nights.next()).isBefore(LocalDate.of(2027, 6, 1));
            assertThat(nights.run().met()).isTrue();
            proposals.now().ifPresent(p -> proposals.approve(p.id(), "you", p.approver(), true));
        }
        return proposals.question().orElseThrow();
    }

    private Proposals.Decision answer(String keep, String quick) {
        return proposals.answer(EXPORTS, "you", "finance", keep, quick, "Exports the accountants open every month.");
    }

    @Test
    void itAsksOnlyWhenNothingIsLeftToDeleteOrMoveAndBuysNothingMeanwhile() {
        Proposals.Question q = asked();
        assertThat(governor.now().orElseThrow().night()).isEqualTo("2027-03-18");

        assertThat(q.dataset()).isEqualTo(EXPORTS.toString());
        assertThat(q.owner()).isNull();
        assertThat(q.items()).isEqualTo(8);
        assertThat(proposals.now()).isEmpty();
        assertThat(proposals.decisions()).extracting(Proposals.Decision::action)
                .contains(Proposals.DELETE, Proposals.MOVE).doesNotContain(Proposals.BUY);
        assertThat(standing.view().tight().full()).isFalse();
    }

    @Test
    void keptAndQuickItStaysSoTheSmallestStorageThatLastsIsBoughtAndItDoesLast() throws IOException {
        asked();
        assertThat(answer("P1Y", null).needs()).hasToString("{\"keep\":\"P1Y\"}");
        assertThat(proposals.question()).as("nobody is asked twice").isEmpty();
        assertThatThrownBy(() -> answer("P1Y", null)).hasMessageContaining("already says");

        Proposals.Proposal p = proposals.now().orElseThrow();
        assertThat(p.action()).isEqualTo(Proposals.BUY);
        assertThat(p.purchase().size()).isEqualTo(50_000_000);
        assertThat(p.purchase().needed()).isBetween(40_000_001L, 50_000_000L);
        assertThat(p.purchase().monthly()).isEqualByComparingTo("5");
        assertThatThrownBy(() -> proposals.approve(p.id(), "you", "finance", false)).hasMessageContaining("in charge");
        assertThatThrownBy(() -> proposals.approve(p.id(), "you", Proposals.IN_CHARGE, true)).hasMessageContaining("one at a time");

        Proposals.Decision d = proposals.approve(p.id(), "you", Proposals.IN_CHARGE, false);

        assertThat(d.made()).isEqualTo(d.promised()).isEqualTo(10_000_000);
        assertThat(disk.usage().size()).isEqualTo(50_000_000);
        assertThat(proposals.now()).isEmpty();
        while (nights.next().isBefore(LocalDate.of(2027, 10, 1))) {
            assertThat(nights.run().met()).isTrue();
            assertThat(disk.usage().used()).isLessThanOrEqualTo(45_000_000);
            assertThat(proposals.now()).isEmpty();
            assertThat(proposals.question()).isEmpty();
        }

        // The app started again: the disk is the size the catalogue now says.
        catalogue.close();
        try (var again = config.catalogue(env, records)) {
            assertThat(config.disk(records, again).usage().size()).isEqualTo(50_000_000);
        }
    }

    @Test
    void ifItNeedntBeQuickItMovesAndNothingIsBought() throws IOException {
        asked();
        answer("P1Y", "P0D");

        Proposals.Proposal p = proposals.now().orElseThrow();
        assertThat(p.action()).isEqualTo(Proposals.MOVE);
        assertThat(p.dataset()).isEqualTo(EXPORTS.toString());
        assertThat(p.undated()).isTrue();
        assertThat(proposals.approve(p.id(), "you", Proposals.IN_CHARGE, false).items()).isEqualTo(8);

        assertThat(proposals.now()).isEmpty();
        assertThat(proposals.question()).isEmpty();
        nights.until(LocalDate.of(2027, 6, 1));
        assertThat(proposals.decisions()).extracting(Proposals.Decision::action).doesNotContain(Proposals.BUY);
        assertThat(proposals.now()).isEmpty();
        // Started again, what moved isn't made anew.
        assertThat(config.disk(records, 40_000_000).list(OldExports.FOLDER)).isEmpty();
    }

    @Test
    void aQuestionNobodyAnswersDoesntHoldUpStorageOnceTheDiskWouldFill() {
        asked();
        // A smaller disk, so that what must stay soon doesn't fit at all.
        long small = 35_900_000;
        var now = CapacityConfig.storage(catalogue.current(), Store.DISK);
        catalogue.append(Proposals.GOVERNOR, Store.DISK, java.util.Map.of("storage", new dev.amorphic.delivery.Storage(small,
                now.step(), now.delay(), now.price(), now.currency()).json()), "For this test.");
        disk.resize(small);

        assertThat(standing.view().tight().full()).isTrue();
        assertThat(proposals.question()).as("it still asks").isPresent();
        Proposals.Proposal p = proposals.now().orElseThrow();
        assertThat(p.action()).isEqualTo(Proposals.BUY);
        proposals.approve(p.id(), "you", Proposals.IN_CHARGE, false);

        nights.until(LocalDate.of(2027, 6, 1));
        assertThat(nights.all()).allSatisfy(n -> assertThat(n.met()).isTrue());
        assertThat(disk.list(OldExports.FOLDER)).as("what nobody described is left alone").hasSize(8);
    }

    @Test
    void anAnswerCanComeBeforeTheQuestionAndHasToMakeSense() {
        assertThatThrownBy(() -> answer("P1Y", null)).hasMessageContaining("no night has run");
        nights.run();
        assertThatThrownBy(() -> answer("soon", null)).hasMessageContaining("'keep' is a period");
        assertThatThrownBy(() -> answer("P1Y", "P2Y")).hasMessageContaining("longer than it is kept");
        assertThatThrownBy(() -> proposals.answer(Address.parse("pkg:dataset/orders"), "you", "intake", "P1Y", null, "Orders."))
                .hasMessageContaining("already says");
        assertThat(proposals.decisions()).isEmpty();

        answer("P1Y", null);

        assertThat(holdings.owner(EXPORTS)).contains("finance");
        assertThat(holdings.view(LocalDate.of(2026, 10, 1)).kinds()).noneMatch(Holdings.Kind::ask);
        // Their names don't say how old they are, so a year is counted from the night they were first seen.
        assertThat(holdings.allowed(EXPORTS, LocalDate.of(2027, 9, 30), dev.amorphic.delivery.Retention.Allows.DELETE)).isEmpty();
        assertThat(holdings.allowed(EXPORTS, LocalDate.of(2027, 10, 1), dev.amorphic.delivery.Retention.Allows.DELETE)).hasSize(8);
    }
}
