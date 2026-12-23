package dev.amorphic.planner;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Keeps the example in README.md true: its contracts are the ones planned with, and its answers are the planner's. */
class ReadmeTest {

    static final Address BAKE = Address.parse("pkg:kitchen/bake@1.0");

    final Problem kitchen = ProblemYaml.load("readme.yaml").problem();

    @Test
    void thePageShowsWhatThePlannerAnswers() throws IOException {
        Set<Address> noOven = new HashSet<>(kitchen.available());
        noOven.remove(BAKE);
        Map<String, Clause> noMoney = Map.of("ingredients", kitchen.have().get("ingredients"));

        String answers = String.join("\n",
                "cheapest first:           " + answer(kitchen.have(), kitchen.available(), List.of("pence")),
                "quickest first:           " + answer(kitchen.have(), kitchen.available(), List.of("minutes")),
                "no oven:                  " + answer(kitchen.have(), noOven, List.of("pence")),
                "no oven, and no money:    " + answer(noMoney, noOven, List.of("pence")));

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + answers + "\n```");
    }

    @Test
    void thePagesContractsAreTheOnesPlannedWith() throws IOException {
        String page = Files.readString(Path.of("README.md"));
        String yaml = page.substring(page.indexOf("```yaml\n") + 8);
        List<String> used = Files.readAllLines(Path.of("src/test/resources/problems/readme.yaml"));

        assertThat(yaml.substring(0, yaml.indexOf("```")).lines()).isNotEmpty().isSubsetOf(new LinkedHashSet<>(used));
    }

    private String answer(Map<String, Clause> have, Set<Address> available, List<String> weigh) {
        return switch (Planner.plan(new Problem(kitchen.name(), have, kitchen.want(), kitchen.catalogued(), available,
                kitchen.catalogueChangeNumber(), weigh))) {
            case PlanResult.Found found -> String.join(", then ", found.plan().steps().stream().map(Action::name).toList())
                    + " (" + found.plan().cost().measures().get("pence") + "p, " + found.plan().cost().measures().get("minutes") + " minutes)";
            case PlanResult.NoPlan none -> "no plan. It would help to have " + none.wouldHelp();
        };
    }
}
