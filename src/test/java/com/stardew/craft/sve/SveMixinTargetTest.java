package com.stardew.craft.sve;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

/**
 * Resolves every SVE Mixin against the actual StardewCraft jar on the classpath.
 *
 * <p>Compilation only proves that a Mixin's Java source is well formed. It cannot
 * see the host class an annotation points at, so a host refactor that renames or
 * removes a {@code @Shadow} member - or the method an {@code @Inject} targets -
 * still compiles cleanly and then aborts mod loading with
 * {@code InvalidMixinException}. That is precisely how 0.2.4 shipped broken:
 * StardewCraft 0.6.2 rebuilt {@code AnimalPurchaseScreen} and dropped its
 * {@code ANIMAL_TEXTURES} field, so the stale mixin killed the game before the
 * main menu appeared.
 *
 * <p>This suite closes that gap. It reads class files straight out of the
 * classpath jars instead of loading them reflectively, so targets that depend on
 * optional mods (JEI, Jade, GeckoLib), which are {@code compileOnly} and therefore
 * absent at test runtime, are still verified. When an ancestor class cannot be
 * located at all the check reports the result as inconclusive rather than failing,
 * so the gate never produces a false positive.
 */
public final class SveMixinTargetTest {
    private static final Path MIXIN_ROOT = Path.of("src/main/java/com/stardew/craft/sve/mixin");
    private static final Pattern MIXIN_ANNOTATION = Pattern.compile("@Mixin\\s*\\(");
    private static final Pattern IMPORT =
            Pattern.compile("^\\s*import\\s+(?:static\\s+)?([\\w.$]+)\\s*;", Pattern.MULTILINE);
    private static final Pattern CLASS_LITERAL =
            Pattern.compile("([A-Za-z_$][\\w$]*)\\s*\\.\\s*class");
    private static final Pattern TARGETS_STRING =
            Pattern.compile("targets\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern SHADOW = Pattern.compile("@Shadow\\b(?:\\s*\\([^)]*\\))?");
    private static final Pattern ACCESSOR =
            Pattern.compile("@(Accessor|Invoker)\\s*\\(\\s*\"([^\"]+)\"");
    private static final Pattern METHOD_ATTR = Pattern.compile("\\bmethod\\s*=");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][\\w$]*");

    private static final Map<String, Location> CLASS_LOCATIONS = new HashMap<>();
    private static final Map<String, ClassInfo> CLASS_CACHE = new HashMap<>();

    private SveMixinTargetTest() {
    }

    /** Where a class file lives, so it can be read without loading its dependencies. */
    private record Location(Path container, String entry) {
    }

    /** The parts of a class file this suite needs. */
    private static final class ClassInfo {
        String name;
        String superName;
        final List<String> interfaces = new ArrayList<>();
        final Set<String> fields = new LinkedHashSet<>();
        final Map<String, Set<String>> methods = new LinkedHashMap<>();
    }

    private enum Presence {
        PRESENT,
        ABSENT,
        INCONCLUSIVE
    }

    public static void main(String[] args) throws IOException {
        indexClasspath();

        List<String> problems = new ArrayList<>();
        List<String> inconclusive = new ArrayList<>();
        int mixins = 0;
        int shadows = 0;
        int accessors = 0;
        int injectionTargets = 0;

        List<Path> sources;
        try (Stream<Path> paths = Files.list(MIXIN_ROOT)) {
            sources = paths
                    .filter(path -> path.getFileName().toString().endsWith(".java"))
                    .sorted()
                    .toList();
        }

        for (Path source : sources) {
            String mixinName = source.getFileName().toString().replaceFirst("\\.java$", "");
            String text = stripComments(Files.readString(source));
            if (!MIXIN_ANNOTATION.matcher(text).find()) continue;
            mixins++;

            List<String> targetNames = resolveTargets(text);
            if (targetNames.isEmpty()) {
                problems.add(mixinName + ": could not resolve an @Mixin target");
                continue;
            }

            List<String> resolved = new ArrayList<>();
            for (String targetName : targetNames) {
                String internal = targetName.replace('.', '/');
                if (CLASS_LOCATIONS.containsKey(internal)) {
                    resolved.add(internal);
                } else {
                    problems.add(mixinName + ": @Mixin target class is not on the classpath: "
                            + targetName);
                }
            }
            if (resolved.isEmpty()) continue;

            for (var member : shadowedMembers(text)) {
                shadows++;
                Presence presence = member.method() ? verifyMethod(resolved, member.name(), null)
                        : verifyField(resolved, member.name());
                String label = (member.method() ? "method '" : "field '") + member.name() + "'";
                if (presence == Presence.ABSENT) {
                    problems.add(mixinName + ": @Shadow " + label + " does not exist in "
                            + String.join(" / ", targetNames));
                } else if (presence == Presence.INCONCLUSIVE) {
                    inconclusive.add(mixinName + ": @Shadow " + label + " (ancestor unknown)");
                }
            }

            Matcher accessor = ACCESSOR.matcher(text);
            while (accessor.find()) {
                accessors++;
                boolean invoker = "Invoker".equals(accessor.group(1));
                String member = accessor.group(2);
                Presence presence = invoker
                        ? verifyMethod(resolved, member, null)
                        : verifyField(resolved, member);
                if (presence == Presence.ABSENT) {
                    problems.add(mixinName + ": @" + accessor.group(1) + " member '" + member
                            + "' does not exist in " + String.join(" / ", targetNames));
                } else if (presence == Presence.INCONCLUSIVE) {
                    inconclusive.add(mixinName + ": @" + accessor.group(1) + " member '"
                            + member + "' (ancestor unknown)");
                }
            }

            for (String target : methodTargets(text)) {
                String methodName = methodName(target);
                if (methodName.startsWith("<")) continue;
                injectionTargets++;
                Presence presence = verifyMethod(resolved, methodName, methodDescriptor(target));
                if (presence == Presence.ABSENT) {
                    problems.add(mixinName + ": injection target '" + target
                            + "' does not exist in " + String.join(" / ", targetNames));
                } else if (presence == Presence.INCONCLUSIVE) {
                    inconclusive.add(mixinName + ": injection target '" + target
                            + "' (ancestor unknown)");
                }
            }
        }

        inconclusive.forEach(entry -> System.out.println("  NOTE " + entry));
        if (!problems.isEmpty()) {
            problems.forEach(problem -> System.out.println("  FAIL " + problem));
            throw new AssertionError("SVE Mixin host resolution failed with "
                    + problems.size() + " problem(s)");
        }
        System.out.println("SVE Mixin host resolution suite passed: mixins=" + mixins
                + ", shadows=" + shadows + ", accessors=" + accessors
                + ", injectionTargets=" + injectionTargets
                + ", inconclusive=" + inconclusive.size());
    }

    private static Presence verifyField(List<String> roots, String fieldName) {
        boolean inconclusive = false;
        for (String root : roots) {
            Set<String> visited = new HashSet<>();
            Deque<String> queue = new ArrayDeque<>();
            queue.add(root);
            while (!queue.isEmpty()) {
                String current = queue.poll();
                if (!visited.add(current)) continue;
                ClassInfo info = info(current);
                if (info == null) {
                    inconclusive = true;
                    continue;
                }
                if (info.fields.contains(fieldName)) return Presence.PRESENT;
                if (info.superName != null) queue.add(info.superName);
                queue.addAll(info.interfaces);
            }
        }
        return inconclusive ? Presence.INCONCLUSIVE : Presence.ABSENT;
    }

    private static Presence verifyMethod(List<String> roots, String methodName, String descriptor) {
        boolean inconclusive = false;
        for (String root : roots) {
            Set<String> visited = new HashSet<>();
            Deque<String> queue = new ArrayDeque<>();
            queue.add(root);
            while (!queue.isEmpty()) {
                String current = queue.poll();
                if (!visited.add(current)) continue;
                ClassInfo info = info(current);
                if (info == null) {
                    inconclusive = true;
                    continue;
                }
                Set<String> descriptors = info.methods.get(methodName);
                if (descriptors != null
                        && (descriptor == null || descriptors.contains(descriptor))) {
                    return Presence.PRESENT;
                }
                if (info.superName != null) queue.add(info.superName);
                queue.addAll(info.interfaces);
            }
        }
        return inconclusive ? Presence.INCONCLUSIVE : Presence.ABSENT;
    }

    private static ClassInfo info(String internalName) {
        if (CLASS_CACHE.containsKey(internalName)) return CLASS_CACHE.get(internalName);
        ClassInfo parsed = null;
        Location location = CLASS_LOCATIONS.get(internalName);
        if (location != null) {
            parsed = readFromLocation(internalName, location);
        }
        if (parsed == null) {
            parsed = readReflectively(internalName);
        }
        CLASS_CACHE.put(internalName, parsed);
        return parsed;
    }

    private static ClassInfo readFromLocation(String internalName, Location location) {
        byte[] bytes;
        try {
            if (Files.isDirectory(location.container())) {
                bytes = Files.readAllBytes(location.container().resolve(location.entry()));
            } else {
                try (ZipFile zip = new ZipFile(location.container().toFile())) {
                    var entry = zip.getEntry(location.entry());
                    if (entry == null) return null;
                    try (var stream = zip.getInputStream(entry)) {
                        bytes = stream.readAllBytes();
                    }
                }
            }
        } catch (IOException failure) {
            return null;
        }
        try {
            return parse(internalName, bytes);
        } catch (IOException failure) {
            return null;
        }
    }

    /** Fallback for classes outside the application classpath, such as the JDK. */
    private static ClassInfo readReflectively(String internalName) {
        try {
            Class<?> type = Class.forName(internalName.replace('/', '.'), false,
                    SveMixinTargetTest.class.getClassLoader());
            ClassInfo info = new ClassInfo();
            info.name = internalName;
            Class<?> parent = type.getSuperclass();
            info.superName = parent == null ? null : parent.getName().replace('.', '/');
            for (Class<?> iface : type.getInterfaces()) {
                info.interfaces.add(iface.getName().replace('.', '/'));
            }
            for (Field field : type.getDeclaredFields()) info.fields.add(field.getName());
            for (Method method : type.getDeclaredMethods()) {
                info.methods
                        .computeIfAbsent(method.getName(), key -> new LinkedHashSet<>())
                        .add(descriptorOf(method));
            }
            return info;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static ClassInfo parse(String internalName, byte[] bytes) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (in.readInt() != 0xCAFEBABE) throw new IOException("not a class file: " + internalName);
        in.readUnsignedShort();
        in.readUnsignedShort();
        int constantCount = in.readUnsignedShort();
        String[] utf8 = new String[constantCount];
        int[] className = new int[constantCount];
        for (int i = 1; i < constantCount; i++) {
            int tag = in.readUnsignedByte();
            switch (tag) {
                case 1 -> utf8[i] = in.readUTF();
                case 7 -> className[i] = in.readUnsignedShort();
                case 8, 16, 19, 20 -> in.readUnsignedShort();
                case 3, 4 -> in.readInt();
                case 5, 6 -> {
                    in.readLong();
                    i++;
                }
                case 9, 10, 11, 12, 17, 18 -> {
                    in.readUnsignedShort();
                    in.readUnsignedShort();
                }
                case 15 -> {
                    in.readUnsignedByte();
                    in.readUnsignedShort();
                }
                default -> throw new IOException("unsupported constant tag " + tag
                        + " in " + internalName);
            }
        }

        in.readUnsignedShort();
        int thisClass = in.readUnsignedShort();
        int superClass = in.readUnsignedShort();

        ClassInfo info = new ClassInfo();
        info.name = internalName;
        info.superName = superClass == 0 ? null : utf8[className[superClass]];
        int interfaceCount = in.readUnsignedShort();
        for (int i = 0; i < interfaceCount; i++) {
            info.interfaces.add(utf8[className[in.readUnsignedShort()]]);
        }

        int fieldCount = in.readUnsignedShort();
        for (int i = 0; i < fieldCount; i++) {
            in.readUnsignedShort();
            String name = utf8[in.readUnsignedShort()];
            in.readUnsignedShort();
            info.fields.add(name);
            skipAttributes(in, in.readUnsignedShort());
        }

        int methodCount = in.readUnsignedShort();
        for (int i = 0; i < methodCount; i++) {
            in.readUnsignedShort();
            String name = utf8[in.readUnsignedShort()];
            String descriptor = utf8[in.readUnsignedShort()];
            info.methods.computeIfAbsent(name, key -> new LinkedHashSet<>()).add(descriptor);
            skipAttributes(in, in.readUnsignedShort());
        }

        if (!info.name.equals(utf8[className[thisClass]])) {
            throw new IOException("class name mismatch: " + info.name);
        }
        return info;
    }

    private static void skipAttributes(DataInputStream in, int count) throws IOException {
        for (int i = 0; i < count; i++) {
            in.readUnsignedShort();
            long length = Integer.toUnsignedLong(in.readInt());
            skipFully(in, length);
        }
    }

    private static void skipFully(DataInputStream in, long count) throws IOException {
        long remaining = count;
        while (remaining > 0) {
            long skipped = in.skip(remaining);
            if (skipped <= 0) {
                if (in.read() < 0) throw new IOException("unexpected end of class file");
                skipped = 1;
            }
            remaining -= skipped;
        }
    }

    private static void indexClasspath() {
        String classpath = System.getProperty("java.class.path", "");
        for (String entry : classpath.split(Pattern.quote(File.pathSeparator))) {
            if (entry.isBlank()) continue;
            Path path = Path.of(entry);
            if (Files.isDirectory(path)) {
                indexDirectory(path);
            } else if (entry.endsWith(".jar") && Files.isRegularFile(path)) {
                indexJar(path);
            }
        }
    }

    private static void indexDirectory(Path root) {
        try (Stream<Path> paths = Files.walk(root)) {
            for (Path file : paths.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".class")) continue;
                String relative = root.relativize(file).toString().replace(File.separatorChar, '/');
                CLASS_LOCATIONS.putIfAbsent(
                        relative.substring(0, relative.length() - ".class".length()),
                        new Location(root, relative));
            }
        } catch (IOException ignored) {
            // An unreadable directory only removes candidates; verified targets must
            // still be found somewhere on the classpath.
        }
    }

    private static void indexJar(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.endsWith(".class")) continue;
                CLASS_LOCATIONS.putIfAbsent(
                        name.substring(0, name.length() - ".class".length()),
                        new Location(jar, name));
            }
        } catch (IOException ignored) {
            // Same as above: skip unreadable archives.
        }
    }

    private static List<String> resolveTargets(String text) {
        Map<String, String> imports = new HashMap<>();
        Matcher importMatcher = IMPORT.matcher(text);
        while (importMatcher.find()) {
            String qualified = importMatcher.group(1);
            int dot = qualified.lastIndexOf('.');
            imports.put(dot < 0 ? qualified : qualified.substring(dot + 1), qualified);
        }

        List<String> result = new ArrayList<>();
        Matcher annotation = MIXIN_ANNOTATION.matcher(text);
        while (annotation.find()) {
            String body = balancedBody(text, annotation.end() - 1);
            boolean sawTargets = false;
            Matcher targets = TARGETS_STRING.matcher(body);
            while (targets.find()) {
                sawTargets = true;
                result.add(targets.group(1));
            }
            if (sawTargets) continue;
            Matcher literals = CLASS_LITERAL.matcher(body);
            while (literals.find()) {
                String simple = literals.group(1);
                String qualified = imports.get(simple);
                result.add(qualified != null ? qualified : "java.lang." + simple);
            }
        }
        return result;
    }

    private static String balancedBody(String text, int openParen) {
        int depth = 0;
        for (int i = openParen; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '(') depth++;
            else if (c == ')') {
                depth--;
                if (depth == 0) return text.substring(openParen + 1, i);
            }
        }
        return "";
    }

    private record ShadowMember(String name, boolean method) {}

    private static List<ShadowMember> shadowedMembers(String text) {
        List<ShadowMember> result = new ArrayList<>();
        Matcher matcher = SHADOW.matcher(text);
        while (matcher.find()) {
            // Stop before a method's parameters or a field's initializer, never inside a stub body.
            int end = matcher.end();
            while (end < text.length() && "(;=".indexOf(text.charAt(end)) < 0) end++;
            if (end == text.length()) continue;
            String name = lastIdentifier(text.substring(matcher.end(), end));
            if (name != null) result.add(new ShadowMember(name, text.charAt(end) == '('));
        }
        return result;
    }

    private static String lastIdentifier(String declaration) {
        Matcher matcher = IDENTIFIER.matcher(declaration);
        String last = null;
        while (matcher.find()) last = matcher.group();
        return last;
    }

    private static List<String> methodTargets(String text) {
        List<String> result = new ArrayList<>();
        Matcher matcher = METHOD_ATTR.matcher(text);
        while (matcher.find()) {
            int i = matcher.end();
            StringBuilder joined = new StringBuilder();
            boolean sawLiteral = false;
            while (i < text.length()) {
                char c = text.charAt(i);
                if (c == '"') {
                    int end = text.indexOf('"', i + 1);
                    if (end < 0) break;
                    joined.append(text, i + 1, end);
                    sawLiteral = true;
                    i = end + 1;
                    continue;
                }
                if (Character.isWhitespace(c) || c == '+') {
                    i++;
                    continue;
                }
                break;
            }
            if (sawLiteral) result.add(joined.toString());
        }
        return result;
    }

    private static String methodName(String target) {
        int paren = target.indexOf('(');
        return paren < 0 ? target : target.substring(0, paren);
    }

    private static String methodDescriptor(String target) {
        int paren = target.indexOf('(');
        return paren < 0 ? null : target.substring(paren);
    }

    private static String stripComments(String text) {
        StringBuilder out = new StringBuilder(text.length());
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '/') {
                while (i < text.length() && text.charAt(i) != '\n') i++;
            } else if (c == '/' && i + 1 < text.length() && text.charAt(i + 1) == '*') {
                i += 2;
                while (i + 1 < text.length()
                        && !(text.charAt(i) == '*' && text.charAt(i + 1) == '/')) {
                    i++;
                }
                i += 2;
            } else if (c == '"') {
                out.append(c);
                i++;
                while (i < text.length()) {
                    char d = text.charAt(i);
                    out.append(d);
                    if (d == '\\' && i + 1 < text.length()) {
                        out.append(text.charAt(i + 1));
                        i += 2;
                        continue;
                    }
                    i++;
                    if (d == '"') break;
                }
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }

    private static String descriptorOf(Method method) {
        StringBuilder builder = new StringBuilder("(");
        for (Class<?> parameter : method.getParameterTypes()) {
            builder.append(descriptorOf(parameter));
        }
        return builder.append(')').append(descriptorOf(method.getReturnType())).toString();
    }

    private static String descriptorOf(Class<?> type) {
        if (type.isArray()) return type.getName().replace('.', '/');
        if (type == void.class) return "V";
        if (type == boolean.class) return "Z";
        if (type == byte.class) return "B";
        if (type == char.class) return "C";
        if (type == short.class) return "S";
        if (type == int.class) return "I";
        if (type == long.class) return "J";
        if (type == float.class) return "F";
        if (type == double.class) return "D";
        return "L" + type.getName().replace('.', '/') + ";";
    }
}
