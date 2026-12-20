import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.regex.*;
import java.util.zip.*;

/** Assemble already reobfuscated Forge 1.20.1 mod JARs, preserving their IDs. */
public class MergeMods {
    static final Set<String> IDS = Set.of("cybernpc","cyberraces","cyberclasses","cyberquest");
    static final String MODS = "META-INF/mods.toml";
    static final String PACK = "pack.mcmeta";
    static final String MANIFEST = "META-INF/MANIFEST.MF";
    static final String LOOT_INDEX = "data/forge/loot_modifiers/global_loot_modifiers.json";
    record Input(String id, String version, Path path) {}
    record Source(Input input, JarFile jar, ZipEntry entry) {}

    static String read(JarFile jar, String name) throws IOException {
        ZipEntry e = jar.getEntry(name);
        if (e == null) throw new IOException("Missing " + name + " in " + jar.getName());
        try (InputStream in = jar.getInputStream(e)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static boolean field(String text, String name, String value) {
        return Pattern.compile("(?m)^\\s*" + Pattern.quote(name) +
                "\\s*=\\s*\"" + Pattern.quote(value) + "\"\\s*(?:#.*)?$")
                .matcher(text).find();
    }

    static void write(JarOutputStream out, String name, byte[] bytes) throws IOException {
        JarEntry e = new JarEntry(name);
        e.setTime(0);
        out.putNextEntry(e);
        out.write(bytes);
        out.closeEntry();
    }

    static boolean identical(Source first, JarFile second, ZipEntry entry) throws IOException {
        if (first.entry().getSize() != entry.getSize() || first.entry().getCrc() != entry.getCrc()) return false;
        try (InputStream a = first.jar().getInputStream(first.entry());
             InputStream b = second.getInputStream(entry)) {
            return Arrays.equals(a.readAllBytes(), b.readAllBytes());
        }
    }

    // All modules use Forge's one shared index. Accept only the two-field additive
    // format used by these sources. Fail closed on unfamiliar JSON or replace=true.
    static void collectLoot(JarFile jar, Set<String> modifiers) throws IOException {
        String add = "\"replace\"\\s*:\\s*false";
        String list = "\"entries\"\\s*:\\s*\\[([^\\]]*)\\]";
        String comma = "\\s*,\\s*";
        Matcher match = Pattern.compile("\\s*\\{\\s*(?:" + add + comma + list
                + "|" + list + comma + add + ")\\s*\\}\\s*").matcher(read(jar, LOOT_INDEX));
        if (!match.matches()) throw new IOException("Expected additive Forge loot index in " + jar.getName());
        String contents = match.group(1) == null ? match.group(2) : match.group(1);
        if (contents.isBlank()) return;
        for (String value : contents.split(",", -1)) {
            String entry = value.strip();
            if (!entry.matches("\"[a-z0-9_.-]+:[a-z0-9_./-]+\""))
                throw new IOException("Invalid Forge loot modifier ID in " + jar.getName());
            modifiers.add(entry.substring(1, entry.length()-1));
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 14) throw new IllegalArgumentException("Expected output, version, and four id/version/JAR triples");
        Path output = Path.of(args[0]);
        String release = args[1];
        Set<String> ids = new HashSet<>();
        List<Input> inputs = new ArrayList<>();
        for (int i = 2; i < args.length; i += 3) {
            if (!IDS.contains(args[i]) || !ids.add(args[i])) throw new IOException("Unexpected or duplicate module " + args[i]);
            inputs.add(new Input(args[i], args[i+1], Path.of(args[i+2])));
        }
        List<JarFile> opened = new ArrayList<>();
        Map<String, Source> entries = new TreeMap<>();
        Set<String> mixins = new TreeSet<>();
        Set<String> modifiers = new LinkedHashSet<>();
        String header = null;
        StringBuilder metadata = new StringBuilder();
        try {
            for (Input input : inputs) {
                JarFile jar = new JarFile(input.path().toFile());
                opened.add(jar);
                String toml = read(jar, MODS).replace("\r\n", "\n");
                int start = toml.indexOf("[[mods]]");
                if (start < 0 || toml.contains("${")) throw new IOException("Unexpanded or invalid mod metadata: " + input.id());
                String prefix = toml.substring(0,start).strip();
                String body = toml.substring(start);
                int end = body.indexOf("[[dependencies.");
                String mod = end < 0 ? body : body.substring(0,end);
                if (mod.indexOf("[[mods]]", 8) >= 0 || !field(mod,"modId",input.id()) || !field(mod,"version",input.version()))
                    throw new IOException("Unexpected mod ID/version: " + input.id());
                if (header == null) header = prefix;
                else if (!header.equals(prefix)) throw new IOException("Different mods.toml loader/license headers: " + input.id());
                metadata.append(body.strip()).append("\n\n");
                if (!Pattern.compile("\"pack_format\"\\s*:\\s*15\\b").matcher(read(jar,PACK)).find())
                    throw new IOException("Unexpected resource pack format: " + input.id());
                Manifest manifest = jar.getManifest();
                if (manifest != null) {
                    Attributes attr = manifest.getMainAttributes();
                    String configs = attr.getValue("MixinConfigs");
                    if (configs != null) for (String config : configs.split(",")) {
                        String name = config.trim();
                        if (!name.isEmpty()) {
                            if (jar.getEntry(name) == null) throw new IOException("Missing mixin config " + name);
                            mixins.add(name);
                        }
                    }
                    String type = attr.getValue("FMLModType");
                    if (type != null && !type.equals("MOD")) throw new IOException("Unexpected FMLModType: " + type);
                    if (attr.getValue("Class-Path") != null || "true".equalsIgnoreCase(attr.getValue("Multi-Release")))
                        throw new IOException("Unsupported special manifest: " + input.id());
                }
                for (Enumeration<JarEntry> it = jar.entries(); it.hasMoreElements();) {
                    JarEntry e = it.nextElement();
                    String name = e.getName();
                    if (e.isDirectory() || name.equals(MODS) || name.equals(PACK) || name.equalsIgnoreCase(MANIFEST)) continue;
                    if (name.equals(LOOT_INDEX)) {
                        collectLoot(jar, modifiers);
                        continue;
                    }
                    if (name.startsWith("/") || name.contains("\\") || Arrays.asList(name.split("/")).contains(".."))
                        throw new IOException("Unsafe entry: " + name);
                    String upper = name.toUpperCase(Locale.ROOT);
                    if (upper.startsWith("META-INF/JARJAR/") || upper.equals("MODULE-INFO.CLASS")
                        || upper.startsWith("META-INF/VERSIONS/")
                        || (upper.startsWith("META-INF/") && (upper.endsWith(".SF") || upper.endsWith(".RSA") || upper.endsWith(".DSA") || upper.endsWith(".EC"))))
                        throw new IOException("Unsupported signed, modular, multi-release or nested JAR content: " + name);
                    Source first = entries.putIfAbsent(name,new Source(input,jar,e));
                    if (first != null && !identical(first,jar,e))
                        throw new IOException("Resource/class collision: " + name + " (" + first.input().id() + ", " + input.id() + ")");
                }
            }
            if (!mixins.contains("cyberraces.mixins.json") || !entries.containsKey("cyberraces.refmap.json"))
                throw new IOException("Missing CyberRaces mixin config or production refmap.");
            StringJoiner loot = new StringJoiner(",", "{\"replace\":false,\"entries\":[", "]}\n");
            for (String id : modifiers) {
                String file = "data/" + id.replace(":", "/loot_modifiers/") + ".json";
                if (!entries.containsKey(file)) throw new IOException("Missing Forge loot modifier: " + id);
                loot.add("\"" + id + "\"");
            }
            for (String id : IDS) {
                String prefix = "com/cyberspectraa/" + id + "/";
                if (entries.keySet().stream().noneMatch(n -> n.startsWith(prefix) && n.endsWith(".class")))
                    throw new IOException("Missing compiled classes for " + id);
            }
            Manifest merged = new Manifest();
            Attributes attrs = merged.getMainAttributes();
            attrs.putValue("Manifest-Version","1.0");
            attrs.putValue("FMLModType","MOD");
            attrs.putValue("Implementation-Title","CyberLife");
            attrs.putValue("Implementation-Version",release);
            attrs.putValue("MixinConfigs",String.join(",",mixins));
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(output),merged)) {
                write(out,MODS,(header + "\n\n" + metadata).getBytes(StandardCharsets.UTF_8));
                write(out,PACK,"{\"pack\":{\"description\":\"CyberLife gameplay resources\",\"pack_format\":15}}\n".getBytes(StandardCharsets.UTF_8));
                if (!modifiers.isEmpty()) write(out, LOOT_INDEX, loot.toString().getBytes(StandardCharsets.UTF_8));
                for (Map.Entry<String,Source> row : entries.entrySet()) {
                    JarEntry e = new JarEntry(row.getKey());
                    e.setTime(0);
                    out.putNextEntry(e);
                    try (InputStream in = row.getValue().jar().getInputStream(row.getValue().entry())) {
                        in.transferTo(out);
                    }
                    out.closeEntry();
                }
            }
            try (JarFile result = new JarFile(output.toFile())) {
                if (result.size() != entries.size() + (modifiers.isEmpty() ? 3 : 4))
                    throw new IOException("Unexpected merged entry count");
                read(result,MODS);
                // Read each member to catch ZIP/stream errors before publishing.
                for (Enumeration<JarEntry> it = result.entries(); it.hasMoreElements();) {
                    JarEntry e = it.nextElement();
                    try (InputStream in = result.getInputStream(e)) {
                        CRC32 crc = new CRC32();
                        byte[] buf = new byte[8192];
                        for (int n; (n = in.read(buf)) != -1;) crc.update(buf,0,n);
                        if (crc.getValue() != e.getCrc()) throw new IOException("CRC mismatch: " + e.getName());
                    }
                }
            }
            System.out.println("Packaged four mods into " + output + " (" + entries.size() + " payload entries).");
        } finally {
            for (JarFile jar : opened) jar.close();
        }
    }
}
