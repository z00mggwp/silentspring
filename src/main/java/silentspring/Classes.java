package silentspring;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/** The classes of the program, and which switches are on anywhere, also in its libraries. */
final class Classes {
    final Map<String, ClassNode> own = new TreeMap<>();
    /** Every annotation on any class, also in libraries, with the value of "mode" if it has one */
    final Map<String, Set<String>> onClasses = new HashMap<>();
    boolean usesSpring;

    void add(Path path) throws IOException {
        if (Files.isDirectory(path)) {
            List<Path> files;
            try (Stream<Path> all = Files.walk(path)) {
                files = all.filter(p -> p.toString().endsWith(".class")).toList();
            }
            for (Path file : files) own(Files.readAllBytes(file));
        } else {
            try (InputStream in = Files.newInputStream(path)) {
                byte[] all = in.readAllBytes();
                boolean boot = names(all).stream().anyMatch(n -> n.startsWith("BOOT-INF/classes/") || n.startsWith("WEB-INF/classes/"));
                jar(all, boot, false);
            }
        }
    }

    private static List<String> names(byte[] jar) throws IOException {
        List<String> names = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) names.add(e.getName());
        }
        return names;
    }

    private void jar(byte[] jar, boolean packed, boolean library) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                String name = e.getName();
                if (name.endsWith(".class") && !name.startsWith("META-INF/") && !name.endsWith("module-info.class")) {
                    boolean mine = !library && (!packed || name.startsWith("BOOT-INF/classes/") || name.startsWith("WEB-INF/classes/"));
                    if (mine) own(zip.readAllBytes());
                    else if (library) look(new ClassReader(zip.readAllBytes()));
                } else if (packed && name.endsWith(".jar")) {
                    // Spring's own jars have the switches in examples and tests of themselves
                    if (!name.matches(".*/spring-[^/]*")) jar(zip.readAllBytes(), false, true);
                }
            }
        }
    }

    private void own(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        ClassNode node = new ClassNode();
        reader.accept(node, ClassReader.SKIP_FRAMES);
        own.put(node.name, node);
        look(reader);
    }

    private void look(ClassReader reader) {
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                String name = Type.getType(descriptor).getInternalName();
                if (name.startsWith("org/springframework/")) usesSpring = true;
                Set<String> modes = onClasses.computeIfAbsent(name, k -> new HashSet<>());
                return new AnnotationVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitEnum(String field, String type, String value) {
                        if (field.equals("mode")) modes.add(value);
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
    }

    /** The annotations of something, and the annotations of those annotations if they are part of the program. */
    Map<Kind, AnnotationNode> kinds(List<AnnotationNode> visible) {
        Map<Kind, AnnotationNode> found = new TreeMap<>();
        kinds(visible, found, new HashSet<>());
        return found;
    }

    private void kinds(List<AnnotationNode> visible, Map<Kind, AnnotationNode> found, Set<String> seen) {
        if (visible == null) return;
        for (AnnotationNode annotation : visible) {
            String name = Type.getType(annotation.desc).getInternalName();
            if (!seen.add(name)) continue;
            Kind kind = Kind.of(name);
            if (kind != null) found.putIfAbsent(kind, annotation);
            ClassNode meta = own.get(name);
            if (meta != null) kinds(meta.visibleAnnotations, found, seen);
        }
    }

    boolean has(List<AnnotationNode> visible, String suffix) {
        return visible != null && visible.stream().anyMatch(a -> a.desc.endsWith(suffix));
    }
}
