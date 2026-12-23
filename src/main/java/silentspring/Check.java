package silentspring;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;

/** Looks for annotations that Spring never gets to see. */
final class Check {
    record Finding(String file, int line, String what, String why, String fix) {}

    /** One method calls another one of the same object, without the proxy. */
    private record Call(String from, String to, int line) {}

    private static final BasicValue THIS = new BasicValue(Type.getObjectType("this"));

    private final Classes classes;
    private final Set<Kind> woven = EnumSet.noneOf(Kind.class);
    final List<Finding> findings = new ArrayList<>();
    final Map<Kind, Integer> seen = new TreeMap<>();

    Check(Classes classes) {
        this.classes = classes;
        for (Kind kind : Kind.values()) {
            for (String name : kind.switches) {
                // AspectJ changes the classes themselves, no proxy needed
                if (classes.onClasses.getOrDefault(name, Set.of()).contains("ASPECTJ")) woven.add(kind);
            }
        }
    }

    void run() {
        if (!classes.usesSpring) return;
        for (ClassNode node : classes.own.values()) {
            if ((node.access & (Opcodes.ACC_INTERFACE | Opcodes.ACC_ANNOTATION)) == 0) check(node);
        }
        switches();
        findings.sort(Comparator.comparing(Finding::file).thenComparing(Finding::line));
    }

    private void check(ClassNode node) {
        Map<Kind, AnnotationNode> onClass = classes.kinds(node.visibleAnnotations);
        Map<String, Map<Kind, AnnotationNode>> kinds = new HashMap<>();
        Map<String, MethodNode> methods = new HashMap<>();
        for (MethodNode method : node.methods) {
            Map<Kind, AnnotationNode> direct = classes.kinds(method.visibleAnnotations);
            direct.keySet().removeAll(woven);
            direct.keySet().forEach(k -> seen.merge(k, 1, Integer::sum));
            String key = method.name + method.desc;
            methods.put(key, method);
            misplaced(node, method, direct);
            Map<Kind, AnnotationNode> all = new TreeMap<>(direct);
            // Since Spring 6, methods that are not public count as well
            boolean open = (method.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC)) == 0;
            if (open && !method.name.startsWith("<")) onClass.forEach((k, a) -> { if (!woven.contains(k)) all.putIfAbsent(k, a); });
            kinds.put(key, all);
        }
        if (kinds.values().stream().allMatch(Map::isEmpty)) return;

        List<Call> calls = new ArrayList<>();
        for (MethodNode method : node.methods) calls.addAll(calls(node, method, methods));
        // Nobody calls these, so what they call does not matter
        Set<String> called = new HashSet<>();
        for (Call call : calls) called.add(call.to);
        calls.removeIf(call -> {
            MethodNode from = methods.get(call.from);
            return (from.access & Opcodes.ACC_PRIVATE) != 0 && from.visibleAnnotations == null && !called.contains(call.from);
        });
        boolean byHand = byHand(node);

        for (Kind kind : Kind.values()) {
            Set<String> inside = kind == Kind.TRANSACTIONAL ? inside(calls, kinds, methods) : Set.of();
            Set<String> told = new HashSet<>();
            for (Call call : calls) {
                AnnotationNode wanted = kinds.get(call.to).get(kind);
                MethodNode target = methods.get(call.to);
                if (wanted == null || (target.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) != 0) continue;
                String more = "";
                if (kind == Kind.TRANSACTIONAL) {
                    // Somebody started a transaction with a TransactionTemplate here
                    if (byHand) continue;
                    String own = propagation(wanted);
                    // Without a transaction around it, these have nothing to do
                    if (Set.of("NEVER", "SUPPORTS").contains(own) || own.equals("NOT_SUPPORTED") && !inside.contains(call.from)) continue;
                    if (inside.contains(call.from)) {
                        if (!Set.of("REQUIRES_NEW", "NESTED", "NOT_SUPPORTED").contains(own)) continue;
                        more = ". It asks for " + own + ", but it gets the transaction of the caller";
                    }
                }
                if (!told.add(call.line + call.to)) continue;
                findings.add(new Finding(file(node), call.line, target.name + "() " + (more.isEmpty() ? kind.effect : "runs in the transaction of its caller"),
                        "Called on the same object, so " + name(wanted) + " is skipped" + more,
                        "Move " + target.name + "() to another bean, or call it through one"));
            }
        }
    }

    /** Annotations on methods that a proxy can not take over. */
    private void misplaced(ClassNode node, MethodNode method, Map<Kind, AnnotationNode> kinds) {
        if ((method.access & Opcodes.ACC_SYNTHETIC) != 0) return;
        boolean finalClass = (node.access & Opcodes.ACC_FINAL) != 0;
        String word = (method.access & Opcodes.ACC_PRIVATE) != 0 ? "private" : (method.access & Opcodes.ACC_STATIC) != 0 ? "static"
                : (method.access & Opcodes.ACC_FINAL) != 0 && !finalClass ? "final" : null;
        boolean start = classes.has(method.visibleAnnotations, "/annotation/PostConstruct;");
        for (Map.Entry<Kind, AnnotationNode> one : kinds.entrySet()) {
            if (word != null) {
                findings.add(new Finding(file(node), first(method), method.name + "() " + one.getKey().effect,
                        name(one.getValue()) + " does nothing on a " + word + " method", "Make it public" + (word.equals("private") ? "" : " and not " + word)
                        + (word.equals("private") ? ", and call it from another bean" : "")));
            } else if (start) {
                findings.add(new Finding(file(node), first(method), method.name + "() " + one.getKey().effect,
                        "@PostConstruct runs before the proxy is there, so " + name(one.getValue()) + " is skipped",
                        "Use @EventListener(ApplicationReadyEvent.class) instead of @PostConstruct"));
            }
        }
    }

    /** Used, but never turned on. Only for whole programs: a library does not know who uses it. */
    private void switches() {
        if (!classes.onClasses.containsKey("org/springframework/boot/autoconfigure/SpringBootApplication")
                || classes.own.values().stream().noneMatch(c -> classes.has(c.visibleAnnotations, "/SpringBootApplication;"))) return;
        for (Map.Entry<Kind, Integer> one : seen.entrySet()) {
            Kind kind = one.getKey();
            if (kind.switchName.isEmpty() || kind.switches.stream().anyMatch(classes.onClasses::containsKey)) continue;
            ClassNode program = classes.own.values().stream().filter(c -> classes.has(c.visibleAnnotations, "/SpringBootApplication;")).findFirst().orElseThrow();
            int count = one.getValue();
            findings.add(new Finding(file(program), 0, count + (count == 1 ? " method" : " methods") + ": each " + kind.effect,
                    kind.switchName.get(0) + " is missing", "Put " + kind.switchName.get(0) + " on " + simple(program.name)));
        }
    }

    /** Methods that always run inside a transaction: annotated, or private and only called from such methods. */
    private static Set<String> inside(List<Call> calls, Map<String, Map<Kind, AnnotationNode>> kinds, Map<String, MethodNode> methods) {
        Set<String> inside = new HashSet<>();
        methods.forEach((key, method) -> {
            AnnotationNode annotation = kinds.get(key).get(Kind.TRANSACTIONAL);
            boolean own = annotation != null && !Set.of("NEVER", "SUPPORTS", "NOT_SUPPORTED").contains(propagation(annotation)) && (method.access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL)) == 0;
            boolean called = (method.access & Opcodes.ACC_PRIVATE) != 0 && calls.stream().anyMatch(c -> c.to.equals(key));
            if (own || called) inside.add(key);
        });
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Call call : calls) {
                if ((methods.get(call.to).access & Opcodes.ACC_PRIVATE) != 0 && !inside.contains(call.from)) changed |= inside.remove(call.to);
            }
        }
        return inside;
    }

    private static List<Call> calls(ClassNode node, MethodNode method, Map<String, MethodNode> methods) {
        List<Call> calls = new ArrayList<>();
        if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC | Opcodes.ACC_BRIDGE)) != 0) return calls;
        Frame<BasicValue>[] frames;
        try {
            frames = new Analyzer<>(new Interpreter()).analyze(node.name, method);
        } catch (AnalyzerException e) {
            return calls;
        }
        String from = method.name + method.desc;
        int line = 0;
        AbstractInsnNode[] code = method.instructions.toArray();
        for (int i = 0; i < code.length; i++) {
            if (code[i] instanceof LineNumberNode l) line = l.line;
            Frame<BasicValue> frame = frames[i];
            if (frame == null) continue;
            if (code[i] instanceof MethodInsnNode call && call.getOpcode() != Opcodes.INVOKESTATIC) {
                int arguments = Type.getArgumentTypes(call.desc).length;
                String to = call.name + call.desc;
                if (call.owner.equals(node.name) && methods.containsKey(to) && !call.name.equals("<init>")
                        && frame.getStack(frame.getStackSize() - 1 - arguments) == THIS) calls.add(new Call(from, to, line));
            } else if (code[i] instanceof InvokeDynamicInsnNode lambda) {
                // A lambda or this::method. The first value it takes along is "this"
                int arguments = Type.getArgumentTypes(lambda.desc).length;
                if (arguments == 0 || frame.getStack(frame.getStackSize() - arguments) != THIS) continue;
                for (Object argument : lambda.bsmArgs) {
                    if (argument instanceof Handle handle && handle.getOwner().equals(node.name) && methods.containsKey(handle.getName() + handle.getDesc())
                            && handle.getTag() != Opcodes.H_INVOKESTATIC) calls.add(new Call(from, handle.getName() + handle.getDesc(), line));
                }
            }
        }
        return calls;
    }

    private static final class Interpreter extends BasicInterpreter {
        Interpreter() {
            super(Opcodes.ASM9);
        }

        @Override
        public BasicValue newParameterValue(boolean isInstanceMethod, int local, Type type) {
            return isInstanceMethod && local == 0 ? THIS : super.newParameterValue(isInstanceMethod, local, type);
        }

        @Override
        public BasicValue merge(BasicValue a, BasicValue b) {
            return a == b ? a : a == THIS || b == THIS ? BasicValue.UNINITIALIZED_VALUE.equals(a) || BasicValue.UNINITIALIZED_VALUE.equals(b)
                    ? BasicValue.UNINITIALIZED_VALUE : BasicValue.REFERENCE_VALUE : super.merge(a, b);
        }
    }

    private static boolean byHand(ClassNode node) {
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode one : method.instructions) {
                if (one instanceof MethodInsnNode call && call.owner.startsWith("org/springframework/transaction/")
                        && (call.name.startsWith("execute") || call.name.equals("getTransaction") || call.name.equals("transactional"))) return true;
            }
        }
        return false;
    }

    private static String propagation(AnnotationNode annotation) {
        if (annotation.values == null) return "REQUIRED";
        for (int i = 0; i < annotation.values.size(); i += 2) {
            if (annotation.values.get(i + 1) instanceof String[] value && value[0].matches(".*/(Propagation|Transactional\\$TxType);")) return value[1];
        }
        return "REQUIRED";
    }

    private static int first(MethodNode method) {
        for (AbstractInsnNode one : method.instructions) if (one instanceof LineNumberNode line) return line.line;
        return 0;
    }

    private static String name(AnnotationNode annotation) {
        return "@" + simple(Type.getType(annotation.desc).getInternalName());
    }

    private static String simple(String name) {
        return name.substring(name.lastIndexOf('/') + 1);
    }

    private static String file(ClassNode node) {
        int slash = node.name.lastIndexOf('/');
        return node.name.substring(0, slash + 1) + (node.sourceFile == null ? simple(node.name) : node.sourceFile);
    }
}
