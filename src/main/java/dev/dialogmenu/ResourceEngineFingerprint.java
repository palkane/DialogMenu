package dev.dialogmenu;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** 记录会影响编译或快照恢复的输入；发布链路使用独立的完整 JAR 摘要。 */
final class ResourceEngineFingerprint {
    private static final String PUBLICATION_CONTRACT = "META-INF/dialogmenu/resource-pack-input-contract";

    private ResourceEngineFingerprint() {}

    static String of(Path binary) throws IOException {
        var digest = sha256();
        append(digest, "dialog-resource-engine-v1".getBytes(StandardCharsets.UTF_8));
        try (var zip = new ZipFile(binary.toFile())) {
            var seen = new HashSet<String>();
            for (var entry : zip.stream().filter(e -> !e.isDirectory())
                     .sorted(Comparator.comparing(ZipEntry::getName)).toList()) {
                String name = entry.getName();
                if (!seen.add(name)) throw new IOException("Dialog JAR contains duplicate entry: " + name);
                // 外部发布器读取这条声明；它的存在与内容都不参与 Dialog 编译。
                if (name.equals(PUBLICATION_CONTRACT)) continue;
                append(digest, name.getBytes(StandardCharsets.UTF_8));
                if (runtimeBenchmark(name)) {
                    append(digest, new byte[0]);
                    continue;
                }
                var content = sha256();
                try (var input = zip.getInputStream(entry)) {
                    if (name.equals("plugin.yml") || name.equals("paper-plugin.yml")) {
                        // 仅版本字段与资源行为无关；依赖、入口和其他描述仍进入指纹。
                        var metadata = new String(input.readAllBytes(), StandardCharsets.UTF_8)
                            .replaceFirst("(?m)^version: [0-9]+\\.[0-9]+\\.[0-9]+$", "version: <release>");
                        content.update(metadata.getBytes(StandardCharsets.UTF_8));
                    } else {
                        new DigestInputStream(input, content).transferTo(java.io.OutputStream.nullOutputStream());
                    }
                }
                append(digest, content.digest());
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static boolean runtimeBenchmark(String name) {
        // 精确列举现有类；未来新增内部类也默认纳入。插件入口仍含编译预览上下文，不能忽略。
        return switch (name) {
            case "dev/dialogmenu/MenuBench$Delivery.class",
                "dev/dialogmenu/MenuBench$Delivery$Result.class" -> true;
            default -> false;
        };
    }

    private static void append(MessageDigest digest, byte[] value) {
        digest.update(ByteBuffer.allocate(4).putInt(value.length).array());
        digest.update(value);
    }

    private static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException error) { throw new AssertionError(error); }
    }
}
