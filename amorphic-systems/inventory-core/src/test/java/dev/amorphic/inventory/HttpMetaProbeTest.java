package dev.amorphic.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** The inventory asks each remote service who it is, in the shape services answer {@code /meta} (spec 03). */
class HttpMetaProbeTest {

    static final Duration T = Duration.ofSeconds(1);

    @Test
    void readsWhoAnswered() throws Exception {
        String meta = """
                {"identity": "greeter-1", "realises": "pkg:amorphic/greeter@1.0?lang=java", "host": null}
                """;
        try (Stub s = new Stub("/meta", p -> new Stub.Reply(200, meta))) {
            assertThat(new HttpMetaProbe().ask(s.url + "/", T))
                    .isEqualTo(MetaCheck.answered("greeter-1", "pkg:amorphic/greeter@1.0?lang=java"));
        }
    }

    @Test
    void aServiceWithoutMetaSaysSoInPlainWords() throws Exception {
        try (Stub s = new Stub("/", p -> new Stub.Reply(404, "not found"))) {
            MetaCheck m = new HttpMetaProbe().ask(s.url, T);
            assertThat(m.answered()).isFalse();
            assertThat(m.detail()).isEqualTo(s.url + "/meta answered HTTP 404, so it can't say who it is");
        }
    }

    @Test
    void nothingListeningIsUnreachable() {
        MetaCheck m = new HttpMetaProbe().ask("http://127.0.0.1:1", T);
        assertThat(m.answered()).isFalse();
        assertThat(m.detail()).contains("unreachable");
    }
}
