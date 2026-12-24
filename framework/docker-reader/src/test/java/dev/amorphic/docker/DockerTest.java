package dev.amorphic.docker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.docker.Docker.Said;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What the reader says to Docker, and what it makes of the answers, with nobody's Docker needed. */
class DockerTest {

    final List<String> given = new ArrayList<>();
    String ids = "one\ntwo\n";
    Said containers = new Said(0, "[{\"Id\":\"one\",\"Image\":\"i\",\"State\":{\"Running\":true}},{\"Id\":\"two\",\"Image\":\"i\"}]", "");
    String info = "{\"ID\":\"x\"}";

    Docker docker() {
        return new Docker(words -> {
            given.add(String.join(" ", words));
            return switch (words.getFirst()) {
                case "info" -> new Said(0, info, "");
                case "ps" -> new Said(0, ids, "");
                case "container" -> containers;
                case "image" -> new Said(1, "[]\n", "Error response from daemon: No such image: i\n");
                case "network", "stats" -> new Said(0, "{\"a\":1}\n{\"a\":2}\n", "");
                default -> throw new AssertionError(words);
            };
        });
    }

    @Test
    void itOnlyEverAsks() {
        Docker.Answers said = docker().ask();

        assertThat(given).containsExactly("info --format json", "network ls --no-trunc --format json",
                "ps --all --quiet --no-trunc", "container inspect one two", "image inspect i",
                "stats --no-stream --no-trunc --format json");
        assertThat(said.networks()).hasSize(2);
        assertThat(said.containers()).hasSize(2);
        assertThat(said.images()).isEmpty();
    }

    @Test
    void nothingIsMeasuredIfNothingRuns() {
        ids = "";
        assertThat(docker().ask().containers()).isEmpty();
        assertThat(given).noneMatch(c -> c.startsWith("stats") || c.contains("inspect"));

        ids = "two\n";
        containers = new Said(0, "[{\"Id\":\"two\",\"Image\":\"i\",\"State\":{\"Running\":false}}]", "");
        assertThat(docker().ask().containers()).hasSize(1);
        assertThat(given).noneMatch(c -> c.startsWith("stats"));
    }

    @Test
    void oneThatWentWhileItWasAskingIsLeftOut() {
        containers = new Said(1, "[{\"Id\":\"one\",\"Image\":\"i\"}]", "Error response from daemon: No such container: two\n");
        assertThat(docker().ask().containers()).hasSize(1);
    }

    @Test
    void anythingElseThatGoesWrongStopsIt() {
        containers = new Said(1, "[]", "permission denied\n");
        assertThatThrownBy(docker()::ask).isInstanceOf(Docker.Unavailable.class)
                .hasMessage("Docker wouldn't answer 'container inspect': permission denied");
        info = "{\"ServerErrors\":[\"Cannot connect to the Docker daemon\"]}";
        assertThatThrownBy(docker()::ask).hasMessage("Docker isn't answering: Cannot connect to the Docker daemon");
        info = "{\"PASSWORD\":oops";
        assertThatThrownBy(docker()::ask).hasMessage("Docker gave an answer that can't be read");
        info = "";
        assertThatThrownBy(docker()::ask).hasMessage("Docker said nothing about this computer");
        assertThatThrownBy(new Docker(words -> new Said(1, "{\"ID\":\"x\"}", "\nit is asleep\n"))::ask)
                .hasMessage("Docker wouldn't answer 'info --format json': it is asleep");
    }
}
