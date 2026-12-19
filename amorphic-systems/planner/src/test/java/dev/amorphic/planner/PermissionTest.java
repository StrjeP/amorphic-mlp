package dev.amorphic.planner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.amorphic.addressing.Address;
import dev.amorphic.planner.Permission.Use;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** A printer outside the kitchen may be sent a recipe card, never the cook's own signed recipe. */
class PermissionTest {

    static final Clause RECIPE = Clause.parse("pkg:schema/recipe@1.0");
    static final Action COPY = Action.of("pkg:amorphic/copy-out@1.0?lang=java", new Contract(
            Address.parse("pkg:schema/copy-out-request@1.0"), Map.of("recipe", RECIPE),
            Map.of("card", Clause.parse("pkg:schema/card@1.0 is unsigned"))));
    static final Contract PRINT = new Contract(Address.parse("pkg:schema/print-request@1.0"), Map.of("recipe", RECIPE),
            Map.of("page", Clause.parse("pkg:schema/page@1.0")));

    static Permission read(String json) throws Exception {
        return Permission.read(new ObjectMapper().readTree(json));
    }

    static List<String> plan(Contract print) {
        Action printer = Action.of("pkg:amorphic/print@1.0?press=outside", print);
        Problem problem = new Problem("page", Map.of("recipe", RECIPE), Set.of(Clause.parse("pkg:schema/page@1.0")),
                List.of(COPY, printer), Set.of(COPY.address(), printer.address()), "1");
        return ((PlanResult.Found) Planner.plan(problem)).plan().names();
    }

    @Test
    void theTermsMakeThePlannerAddAStepThatTheContractAloneDoesNot() throws Exception {
        Permission unsigned = read("""
                {"instead": {"pkg:schema/recipe@1.0": "pkg:schema/card@1.0 is unsigned"}}""");

        assertThat(plan(PRINT)).containsExactly("print");
        assertThat(plan(unsigned.on(PRINT))).containsExactly("copy-out", "print");
        assertThat(unsigned.on(COPY.contract()).ensures()).isEqualTo(COPY.contract().ensures());
    }

    @Test
    void aPermissionCoversOnlyTheUsesItNames() throws Exception {
        Permission p = read("""
                {"uses": ["eval", "shadow"], "by": "the head cook", "on": "2026-12-01"}""");

        assertThat(p.covers(Use.SHADOW)).isTrue();
        assertThat(p.covers(Use.SERVE)).isFalse();
        assertThat(p.on()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(p.on(PRINT)).isSameAs(PRINT);
        assertThat(read("{}").covers(Use.EVAL)).isFalse();
    }

    @Test
    void somebodyMustHaveSignedIt() {
        assertThatThrownBy(() -> read("""
                {"uses": ["serve"]}""")).hasMessageContaining("who signed it");
        assertThatThrownBy(() -> read("""
                {"uses": ["everything"]}""")).hasMessageContaining("isn't a use");
    }
}
