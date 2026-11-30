package dev.dialogmenu;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

final class ResourceEngineFingerprintTest {
    static void run(Path directory) throws Exception {
        Path jar = Files.createTempFile(directory, "compiler-", ".jar");
        try {
            String base = fingerprint(jar, "0.3.2", "Entry", "compiler-a", false);
            if (!base.equals(fingerprint(jar, "0.3.3", "Entry", "compiler-a", true)))
                throw new AssertionError("Release version and ZIP metadata must not invalidate a snapshot");
            if (base.equals(fingerprint(jar, "0.3.3", "OtherEntry", "compiler-a", true)))
                throw new AssertionError("Plugin entry point changed without invalidating the snapshot");
            if (base.equals(fingerprint(jar, "0.3.3", "Entry", "compiler-b", true)))
                throw new AssertionError("Compiler change did not invalidate the snapshot");
        } finally {
            Files.deleteIfExists(jar);
        }
    }

    private static String fingerprint(Path jar, String version, String main, String content, boolean reversed) throws Exception {
        var entries = java.util.Map.of("plugin.yml", "version: " + version + "\nmain: " + main + "\n",
            "dev/dialogmenu/FontPack.class", content);
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            var order = reversed ? Comparator.<String>reverseOrder() : Comparator.<String>naturalOrder();
            for (var name : entries.keySet().stream().sorted(order).toList()) {
                var entry = new ZipEntry(name);
                entry.setTime(reversed ? 1_500_000_000_000L : 1_400_000_000_000L);
                zip.putNextEntry(entry);
                zip.write(entries.get(name).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return ResourceEngineFingerprint.of(jar);
    }
}
