package dev.amorphic.lens;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.amorphic.addressing.Address;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** What a lens shows, and which lenses are refused as they are read. */
class LensTest {

    private static Detail detail(Lens lens, Item item, LocalDate on, String aspect, String detail) {
        return lens.see(item, on).get(aspect).details().get(detail);
    }

    private static void refused(String lens, String from, String to, String why) {
        String text = Ana.text(lens);
        assertThat(text).contains(from);
        assertThatThrownBy(() -> Lens.parse(text.replace(from, to))).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(why);
    }

    @Test
    void theAgeIsWorkedOutOnTheDayItIsAsked() {
        Lens ward = Ana.lens("ward-patient");
        assertThat(detail(ward, Ana.ana(), LocalDate.of(2027, 3, 13), "patient", "age"))
                .isInstanceOfSatisfying(Detail.Shown.class, s -> assertThat(s.value().asInt()).isEqualTo(34));
        assertThat(detail(ward, Ana.ana(), LocalDate.of(2027, 3, 14), "patient", "age"))
                .isInstanceOfSatisfying(Detail.Shown.class, s -> assertThat(s.value().asInt()).isEqualTo(35));
    }

    @Test
    void notRecordedIsNeverShownAsNone() {
        Lens ward = Ana.lens("ward-patient");
        for (String body : new String[] {null, "{}", "{ list: null }"}) {
            assertThat(detail(ward, Ana.with("allergies", body), Ana.TODAY, "allergies", "allergic-to"))
                    .isEqualTo(Detail.NOT_RECORDED);
        }
        assertThat(detail(ward, Ana.with("allergies", "{ list: [] }"), Ana.TODAY, "allergies", "allergic-to"))
                .isInstanceOfSatisfying(Detail.Shown.class, s -> assertThat(s.value()).isEmpty());
    }

    @Test
    void whatCantBeWorkedOutIsSaidAndNotGuessed() {
        Lens ward = Ana.lens("ward-patient");
        assertThat(detail(ward, Ana.with("birth", "{ date: about 1992 }"), Ana.TODAY, "patient", "age"))
                .isEqualTo(new Detail.NotShown("what is recorded isn't a date"));
        assertThat(detail(ward, Ana.with("birth", "{ date: 2030-01-01 }"), Ana.TODAY, "patient", "age"))
                .isEqualTo(new Detail.NotShown("the date recorded hasn't come yet"));
    }

    @Test
    void aGroupOfDetailsIsNeverCopied() {
        Lens ward = Ana.lens("ward-patient");
        for (String body : new String[] {"{ list: { drug: penicillin, told-by: her mother } }",
            "{ list: [{ drug: penicillin, told-by: her mother }] }"}) {
            assertThat(detail(ward, Ana.with("allergies", body), Ana.TODAY, "allergies", "allergic-to"))
                    .isEqualTo(new Detail.NotShown("what is recorded isn't one value, or a list of them"));
        }
    }

    @Test
    void itReadsOnlyWhatItSaysItReads() {
        refused("ward-patient", "reads: [birth, blood, allergies]", "reads: [birth, blood]",
                "uses allergies.list, but doesn't say that it reads allergies");
        refused("ward-patient", "reads: [birth, blood, allergies]", "reads: [birth, blood, allergies, finances]",
                "reads finances, and uses nothing from it");
    }

    @Test
    void itHasToBeHonestAboutWhatItLeavesOut() {
        refused("ward-patient", "  birth.date: only the age matters here\n", "", "so it has to say that it leaves out birth.date");
        refused("family", "  birth.date:", "  birth.place: a secret\n  birth.date:", "says that it leaves out birth.place, and shows it");
        refused("wake-check", "  name.family:", "  finances: not needed\n  name.family:", "but never reads finances");
    }

    @Test
    void aLensThatIsntCompleteIsRefused() {
        refused("wake-check", "pkg:lens/wake-check@1.0", "pkg:lens/wake-check", "a lens is called");
        refused("wake-check", "owner: { name: ward records }", "", "needs an owner");
        refused("wake-check", ", purpose: check-awake", "", "needs a purpose");
        refused("wake-check", "needs: [call-them]", "needs: [age]", "needs patient.age, but doesn't show it");
        refused("wake-check", "{ copy: name.known-as }", "{ script: rm }", "there is no rule called 'script'");
        refused("wake-check", "reads:", "write-back: yes\nreads:", "can't be read");
        refused("wake-check", "reads:", "owner: { name: somebody else }\nreads:", "can't be read");
    }

    @Test
    void eachPartHasAFormOfItsOwn() {
        assertThat(Ana.lens("ward-patient").see(Ana.ana(), Ana.TODAY).get("allergies").schema())
                .isEqualTo(Address.parse("pkg:schema/allergies@1.0"));
    }

    @Test
    void anItemInALogGivesNothingAway() {
        assertThat(Ana.ana().toString()).isEqualTo("pkg:person/ana");
    }
}
