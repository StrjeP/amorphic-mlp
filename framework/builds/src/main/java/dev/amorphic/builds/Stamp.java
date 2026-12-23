package dev.amorphic.builds;

import dev.amorphic.addressing.Address;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Collectors;

/**
 * What a jar says it is, written in its manifest when it is made and read back from the jar afterwards. So what is
 * inside a build comes from the build, not from what somebody declared about it.
 */
public final class Stamp {

    private static final Attributes.Name ADDRESS = new Attributes.Name("Amorphic-Address");
    private static final Attributes.Name SUPPLIER = new Attributes.Name("Amorphic-Supplier");
    private static final Attributes.Name USES = new Attributes.Name("Amorphic-Uses");

    private Stamp() {
    }

    /** The manifest to put in a jar. */
    public static Manifest manifest(Address address, String supplier, List<Address> uses) {
        var manifest = new Manifest();
        Attributes main = manifest.getMainAttributes();
        main.put(Attributes.Name.MANIFEST_VERSION, "1.0");
        main.put(ADDRESS, address.toString());
        if (!supplier.isEmpty()) {
            main.put(SUPPLIER, supplier);
        }
        if (!uses.isEmpty()) {
            main.put(USES, uses.stream().map(Address::toString).collect(Collectors.joining(" ")));
        }
        return manifest;
    }

    /** Reads one jar of a build. */
    public static Part read(Path jar) throws IOException {
        try (var file = new JarFile(jar.toFile())) {
            Manifest manifest = file.getManifest();
            String address = manifest == null ? null : manifest.getMainAttributes().getValue(ADDRESS);
            if (address == null) {
                throw new IOException(jar + " doesn't say what it is (no " + ADDRESS + " in its manifest)");
            }
            Attributes main = manifest.getMainAttributes();
            String uses = main.getValue(USES);
            return new Part(Address.parse(address), main.getValue(SUPPLIER) == null ? "" : main.getValue(SUPPLIER),
                    sha256(Files.readAllBytes(jar)),
                    uses == null ? List.of() : Arrays.stream(uses.split(" ")).map(Address::parse).toList());
        }
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
