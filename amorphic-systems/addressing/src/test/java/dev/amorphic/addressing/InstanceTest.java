package dev.amorphic.addressing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class InstanceTest {

    static final Address GREETER = Address.parse("pkg:amorphic/greeter@1.0.1?lang=java");
    static final Address HOST_APP = Address.parse("pkg:amorphic/front-desk@0.3?lang=java");

    @Test
    void anArtefactIsIdentifiedByItsHash() {
        Instance jar = Instance.artefact(GREETER, "sha256:9eabf5b5");
        assertThat(jar.identity()).isEqualTo("sha256:9eabf5b5");
        assertThat(jar.realises()).isEqualTo(GREETER);
        assertThat(jar.hostInstance()).isEmpty();
    }

    @Test
    void aDeployedServiceKeepsItsIdentityThroughNewHandles() {
        Instance service = Instance.deployed(GREETER, "greeter, deployment 7", null);
        // A restart is a new handle on the same identity; nothing about the instance changes.
        Instance afterRestart = Instance.deployed(GREETER, "greeter, deployment 7", null);
        assertThat(afterRestart).isEqualTo(service);
        // A new artefact is deployed as a new instance.
        Instance next = Instance.deployed(Address.parse("pkg:amorphic/greeter@1.0.2?lang=java"), "greeter, deployment 8", null);
        assertThat(next).isNotEqualTo(service);
    }

    @Test
    void aPartIsNamedByItsHostAndItsName() {
        Instance app = Instance.deployed(HOST_APP, "front-desk, deployment 3", null);
        Instance part = Instance.part(app, "greeter", GREETER);
        assertThat(part.identity()).isEqualTo("front-desk, deployment 3/greeter");
        assertThat(part.hostInstance()).hasValue(app);
        // An instance points to what it realises; it is not on the ladder of logical addresses.
        assertThat(part.realises().rung()).isEqualTo(Rung.IMPLEMENTATION);
    }

    @Test
    void anInstanceIsNamedByAnAddressOfItsOwnKind() {
        Instance service = Instance.deployed(GREETER, "greeter-1", null);

        assertThat(service.address()).isEqualTo(Address.parse("pkg:instance/greeter-1"));
        // A search of the catalogue never finds it: it is of another kind than anything the catalogue holds.
        assertThat(service.address().kind()).isEqualTo("instance").isNotEqualTo(GREETER.kind());
    }

    @Test
    void aPartIsNamedWithItsHost() {
        Instance app = Instance.deployed(HOST_APP, "front-desk-3", null);

        Instance part = Instance.part(app, Instance.partName(GREETER), GREETER);

        assertThat(Instance.partName(GREETER)).isEqualTo("greeter-1.0.1");
        assertThat(part.address()).hasToString("pkg:instance/greeter-1.0.1?host=front-desk-3");
        // A part given a plain name, its host beside it, gets its host in its address too.
        assertThat(new Instance("greeter-1.0.1", GREETER, app).address()).isEqualTo(part.address());
        // A host named by its address names its parts by theirs.
        Instance named = Instance.deployed(HOST_APP, "pkg:instance/front-desk-3", null);
        assertThat(Instance.part(named, "greeter-1.0.1", GREETER).identity())
                .isEqualTo("pkg:instance/greeter-1.0.1?host=front-desk-3");
    }

    @Test
    void aNameIsReadEitherWayAsTheSameInstance() {
        assertThat(Instance.name("greeter-1")).isEqualTo(Instance.name("pkg:instance/greeter-1"));
        assertThat(Instance.same("front-desk-3/greeter", "pkg:instance/greeter?host=front-desk-3")).isTrue();
        assertThat(Instance.same("greeter-1", "greeter-2")).isFalse();
        // An instance made with an address for its identity is the one recorded with the plain name before.
        assertThat(Instance.deployed(GREETER, "pkg:instance/greeter-1", null).address())
                .isEqualTo(Instance.deployed(GREETER, "greeter-1", null).address());
    }

    @Test
    void aPartCantRunInsideAPart() {
        Instance app = Instance.deployed(HOST_APP, "front-desk-3", null);
        Instance part = Instance.part(app, "greeter", GREETER);

        assertThatThrownBy(() -> Instance.part(part, "voice", GREETER))
                .isInstanceOf(AddressException.class).hasMessageContaining("a part can't run inside a part");
        assertThatThrownBy(() -> Instance.name("front-desk-3/greeter/voice"))
                .isInstanceOf(AddressException.class).hasMessageContaining("a part can't run inside a part");
        assertThatThrownBy(() -> Instance.name("pkg:instance/voice?host=front-desk-3/greeter"))
                .isInstanceOf(AddressException.class).hasMessageContaining("can't run inside a part");
    }

    @Test
    void anInstanceNameIsNothingElse() {
        assertThatThrownBy(() -> Instance.name("pkg:amorphic/greeter-1")).isInstanceOf(AddressException.class)
                .hasMessageContaining("an instance is named pkg:instance/<name>");
        assertThatThrownBy(() -> Instance.name("pkg:instance/greeter-1@1.0")).isInstanceOf(AddressException.class);
        assertThatThrownBy(() -> Instance.name("pkg:instance/greeter-1?lang=java")).isInstanceOf(AddressException.class);
        assertThatThrownBy(() -> new Instance("pkg:instance/greeter?host=back-office", GREETER,
                Instance.deployed(HOST_APP, "front-desk-3", null)))
                .isInstanceOf(AddressException.class).hasMessageContaining("but it runs in front-desk-3");
    }

    @Test
    void needsAnIdentityAndWhatItRealises() {
        assertThatThrownBy(() -> Instance.artefact(GREETER, " ")).isInstanceOf(AddressException.class);
        assertThatThrownBy(() -> Instance.artefact(null, "sha256:1")).isInstanceOf(NullPointerException.class);
    }
}
