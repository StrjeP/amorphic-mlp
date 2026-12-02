package dev.amorphic.inventory;

/**
 * Who answered at a bound address (spec 03, section 6): what {@code GET {url}/meta} said, or why it said nothing.
 *
 * @param identity the instance that answered, or null if none did
 * @param realises the address it says it realises (canonical text), or null
 * @param detail   in plain words: who answered, or why nobody did
 */
public record MetaCheck(String identity, String realises, String detail) {

    public boolean answered() {
        return identity != null;
    }

    public static MetaCheck answered(String identity, String realises) {
        return new MetaCheck(identity, realises, identity + ", realising " + realises);
    }

    public static MetaCheck noAnswer(String why) {
        return new MetaCheck(null, null, why);
    }

    /** A local binding: it runs inside the host, so there is nothing separate to ask. */
    public static MetaCheck inProcess() {
        return new MetaCheck(null, null, "runs inside the app");
    }

    /** Nobody asked: the inventory was built without a way to ask. */
    public static MetaCheck notAsked() {
        return new MetaCheck(null, null, "not asked");
    }
}
