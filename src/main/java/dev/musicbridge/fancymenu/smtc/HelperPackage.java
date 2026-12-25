package dev.musicbridge.fancymenu.smtc;

import dev.musicbridge.fancymenu.smtc.HelperException.Reason;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Properties;
import java.util.function.Function;

/** The helper program inside the mod file. The Gradle task {@code packageHelper} puts it there. */
record HelperPackage(byte[] program, String sha256) {

    static final String PROGRAM = "/fmmusicbridge/helper/fmmb-smtc-helper.exe";
    static final String INFO = "/fmmusicbridge/helper/helper.properties";

    /** Far more than the helper needs. Protects against reading a damaged file into memory. */
    private static final int MAX_PROGRAM_BYTES = 16 * 1024 * 1024;

    /** @param resources finds a resource by its absolute name, or returns null */
    static HelperPackage read(Function<String, InputStream> resources) throws HelperException {
        try (InputStream program = resources.apply(PROGRAM); InputStream info = resources.apply(INFO)) {
            if (program == null || info == null) {
                throw new HelperException(Reason.PACKAGE_DAMAGED, "the mod file does not contain the helper");
            }
            Properties properties = new Properties();
            properties.load(info);
            HelperPackage result = new HelperPackage(program.readNBytes(MAX_PROGRAM_BYTES),
                    properties.getProperty("sha256", ""));
            if (!sha256(result.program).equals(result.sha256)) {
                throw new HelperException(Reason.PACKAGE_DAMAGED, "the helper inside the mod file is damaged");
            }
            return result;
        } catch (IOException | IllegalArgumentException exception) {
            throw new HelperException(Reason.PACKAGE_DAMAGED,
                    "the helper inside the mod file cannot be read (" + exception.getClass().getSimpleName() + ")");
        }
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Every Java version provides SHA-256", exception);
        }
    }
}
