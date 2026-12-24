package dev.amorphic.composer;

import static org.assertj.core.api.Assertions.assertThat;

import dev.amorphic.access.LocalBinding;
import dev.amorphic.addressing.Address;
import dev.amorphic.envelope.Aspect;
import dev.amorphic.envelope.Envelope;
import dev.amorphic.envelope.InstanceRef;
import dev.amorphic.topology.TopologyLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Keeps the example in README.md true: its recipe is run here, with a new oven on trial, and the page shows the result. */
class ReadmeTest {

    static final Address FOOD = Address.parse("pkg:schema/food@1.0");

    static Recipe.Step step(String name, String field, String from) {
        return new Recipe.Step(name, Address.parse("pkg:kitchen/" + name + "@1.*"), FOOD, null, null, Map.of(field, from));
    }

    static final Recipe BREAD = new Recipe(Address.parse("pkg:outcome/bread@1.0"), FOOD, "A loaf of bread.", List.of(
            step("mix", "food", "input.food"), step("prove", "food", "mix.food"), step("bake", "food", "prove.food")));

    /** A step that does one thing to the food it is given. */
    static Router.Leg leg(String role, String address, String instance, String does) {
        Address used = Address.parse(address);
        return new Router.Leg(role, used, "local", null, new InstanceRef(instance, used, null), false,
                new LocalBinding(r -> Envelope.reply(r, new Aspect(FOOD,
                        Envelope.body().put("food", r.primary().body().path("food").asText() + does)))));
    }

    static final Router KITCHEN = () -> new Router.Routing() {
        @Override
        public long generation() {
            return 1;
        }

        @Override
        public Router.Route route(Recipe.Step step) {
            return switch (step.name()) {
                case "mix" -> Router.Route.of(leg("serve", "pkg:kitchen/mix@1.0", "mixer-1", ", mixed"));
                case "prove" -> Router.Route.of(leg("serve", "pkg:kitchen/prove@1.0", "shelf-1", ", proved"));
                case "boil" -> Router.Route.of(leg("serve", "pkg:kitchen/boil@1.0", "pan-1", ", boiled"));
                case "stir" -> Router.Route.of(leg("serve", "pkg:kitchen/stir@1.0", "spoon-1", ", stirred"));
                case "whisk" -> Router.Route.of(leg("serve", "pkg:kitchen/whisk@1.0", "whisk-1", ", whisked"));
                case "finish" -> Router.Route.of(leg("serve", "pkg:kitchen/bake@1.0", "oven-1", ", baked"));
                default -> new Router.Route(leg("serve", "pkg:kitchen/bake@1.0", "oven-1", ", baked"),
                        leg("shadow", "pkg:kitchen/bake@1.1", "oven-2", ", burnt"));
            };
        }
    };

    @Test
    void thePageShowsTheRecipeAndWhatItMade() throws IOException {
        StringBuilder recipe = new StringBuilder();
        BREAD.steps().forEach(s -> recipe.append(String.format("%-7s%-23s", s.name(), s.capability()))
                .append("is given ").append(s.with().get("food")).append('\n'));

        Run run = new Composer(() -> List.of(BREAD), KITCHEN, Runnable::run, TopologyLog.inMemory(),
                new InstanceRef("kitchen", Address.parse("pkg:kitchen/app@1.0"), null), Clock.systemUTC())
                .run(Address.parse("pkg:outcome/bread"), Envelope.request(new Aspect(FOOD, Envelope.body().put("food", "ingredients"))));
        String made = "what you are given:     " + run.result().path("food").asText()
                + "\nfrom the new oven:      " + run.completed().join().shadowResult().path("food").asText();

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + recipe + "```")
                .contains("```text\n" + made + "\n```");
    }

    static Recipe sauce(String version, dev.amorphic.addressing.Visibility who, Recipe.Step... steps) {
        return new Recipe(Address.parse("pkg:outcome/bechamel@" + version), FOOD, "A white sauce.", List.of(steps), null, who);
    }

    @Test
    void thePageShowsARecipeThatUsesAnother() throws IOException {
        Recipe lasagne = new Recipe(Address.parse("pkg:outcome/lasagne@1.0"), FOOD, "A lasagne.", List.of(
                new Recipe.Step("sauce", Address.parse("pkg:outcome/bechamel@1.*"), FOOD, null, null, Map.of("food", "input.food")),
                new Recipe.Step("finish", Address.parse("pkg:kitchen/bake@1.*"), FOOD, null, null, Map.of("food", "sauce.food"))));
        StringBuilder recipe = new StringBuilder();
        lasagne.steps().forEach(s -> recipe.append(String.format("%-8s%-26s", s.name(), s.capability()))
                .append("is given ").append(s.with().get("food")).append('\n'));

        Run run = new Composer(() -> List.of(lasagne,
                sauce("1.0", null, step("boil", "food", "input.food"), step("stir", "food", "boil.food")),
                sauce("1.1", new dev.amorphic.addressing.Visibility(dev.amorphic.addressing.Visibility.Stage.SHADOW, java.util.Set.of()),
                        step("whisk", "food", "input.food"))), KITCHEN, Runnable::run, TopologyLog.inMemory(),
                new InstanceRef("kitchen", Address.parse("pkg:kitchen/app@1.0"), null), Clock.systemUTC())
                .run(Address.parse("pkg:outcome/lasagne"), Envelope.request(new Aspect(FOOD, Envelope.body().put("food", "milk"))));
        String made = "what you are given:     " + run.result().path("food").asText()
                + "\nwith the new sauce:     " + run.completed().join().shadowResult().path("food").asText();

        assertThat(Files.readString(Path.of("README.md"))).contains("```text\n" + recipe + "```")
                .contains("```text\n" + made + "\n```");
    }
}
