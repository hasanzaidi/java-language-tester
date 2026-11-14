package org.hasan.java27;

import module java.base;

import org.junit.jupiter.api.Test;

import javax.net.ssl.SSLContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/// Demonstrates finalized Java features introduced since Java 21 (Java 22 through Java 27).
///
/// Highlights covered:
/// - **Java 22**: Unnamed Variables & Patterns (JEP 456), Foreign Function & Memory API (JEP 454)
/// - **Java 23**: Markdown Documentation Comments (JEP 467)
/// - **Java 24**: Class-File API (JEP 484), Stream Gatherers (JEP 485)
/// - **Java 25**: Module Import Declarations (JEP 511), Flexible Constructor Bodies (JEP 513),
///   Scoped Values (JEP 506), Key Derivation Function API (JEP 510)
/// - **Java 27**: Runtime version 27, G1 default GC (JEP 523), TLS 1.3 support (JEP 527)
public class Java27Test {

    private static final ScopedValue<String> REQUEST_ID = ScopedValue.newInstance();

    sealed interface Shape permits Circle, Rectangle {}
    record Circle(double radius) implements Shape {}
    record Rectangle(double width, double height) implements Shape {}

    static class BaseAccount {
        final String id;

        BaseAccount(String id) {
            this.id = id;
        }
    }

    static class ValidatedAccount extends BaseAccount {
        ValidatedAccount(String rawId) {
            // Java 25: Flexible Constructor Bodies (JEP 513) - validate/transform before super()
            if (rawId == null || rawId.isBlank()) {
                throw new IllegalArgumentException("Account id must not be blank");
            }
            String normalized = rawId.trim().toUpperCase(Locale.ROOT);
            super(normalized);
        }
    }

    @Test
    void testUnnamedVariables() {
        // Java 22: Unnamed Variables (JEP 456)
        int validCount = 0;
        String[] items = {"valid", "invalid", "valid"};
        for (String item : items) {
            try {
                if ("invalid".equals(item)) {
                    throw new IllegalArgumentException("Invalid item");
                }
                validCount++;
            } catch (IllegalArgumentException _) {
                // Unnamed exception variable
            }
        }
        assertThat(validCount).isEqualTo(2);
    }

    @Test
    void testUnnamedPatternVariables() {
        // Java 22: Unnamed Patterns (JEP 456)
        List<Shape> shapes = List.of(new Circle(2.0), new Rectangle(3.0, 4.0));
        List<String> descriptions = shapes.stream()
                .map(shape -> switch (shape) {
                    case Circle(var r) -> "circle:" + r;
                    case Rectangle(_, _) -> "rectangle";
                })
                .toList();

        assertThat(descriptions).containsExactly("circle:2.0", "rectangle");
    }

    @Test
    void testForeignMemoryApi() {
        // Java 22: Foreign Function & Memory (FFM) API (JEP 454)
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment segment = arena.allocate(ValueLayout.JAVA_INT, 3);
            segment.setAtIndex(ValueLayout.JAVA_INT, 0, 10);
            segment.setAtIndex(ValueLayout.JAVA_INT, 1, 20);
            segment.setAtIndex(ValueLayout.JAVA_INT, 2, 30);

            int sum = segment.getAtIndex(ValueLayout.JAVA_INT, 0)
                    + segment.getAtIndex(ValueLayout.JAVA_INT, 1)
                    + segment.getAtIndex(ValueLayout.JAVA_INT, 2);

            assertThat(segment.byteSize()).isEqualTo(12L);
            assertThat(sum).isEqualTo(60);
        }
    }

    @Test
    void testStreamGatherers() {
        // Java 24: Stream Gatherers (JEP 485)
        List<List<Integer>> windows = Stream.of(1, 2, 3, 4, 5)
                .gather(Gatherers.windowFixed(2))
                .toList();
        assertThat(windows).containsExactly(List.of(1, 2), List.of(3, 4), List.of(5));

        List<Integer> runningTotals = Stream.of(1, 2, 3, 4)
                .gather(Gatherers.scan(() -> 0, Integer::sum))
                .toList();
        assertThat(runningTotals).containsExactly(1, 3, 6, 10);
    }

    @Test
    void testClassFileApi() {
        // Java 24: Class-File API (JEP 484)
        ClassDesc generatedClass = ClassDesc.of("org.hasan.java27.GeneratedGreeting");
        byte[] classBytes = ClassFile.of().build(generatedClass, classBuilder ->
                classBuilder.withMethodBody(
                        "greet",
                        MethodTypeDesc.of(ConstantDescs.CD_String),
                        ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC,
                        codeBuilder -> codeBuilder
                                .ldc("Hello from Class-File API")
                                .areturn()
                )
        );

        ClassModel model = ClassFile.of().parse(classBytes);
        assertThat(model.thisClass().asInternalName()).isEqualTo("org/hasan/java27/GeneratedGreeting");
        assertThat(model.methods())
                .extracting(m -> m.methodName().stringValue())
                .containsExactly("greet");
    }

    @Test
    void testFlexibleConstructorBodies() {
        // Java 25: Flexible Constructor Bodies (JEP 513)
        ValidatedAccount account = new ValidatedAccount("  acc-42 ");
        assertThat(account.id).isEqualTo("ACC-42");

        assertThatThrownBy(() -> new ValidatedAccount("   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Account id must not be blank");
    }

    @Test
    void testScopedValues() throws Exception {
        // Java 25: Scoped Values (JEP 506)
        assertThat(REQUEST_ID.isBound()).isFalse();

        String result = ScopedValue.where(REQUEST_ID, "req-100").call(() -> {
            assertThat(REQUEST_ID.isBound()).isTrue();
            String outer = REQUEST_ID.get();
            String inner = ScopedValue.where(REQUEST_ID, "req-200").call(REQUEST_ID::get);
            assertThat(REQUEST_ID.get()).isEqualTo("req-100");
            return outer + "->" + inner;
        });

        assertThat(result).isEqualTo("req-100->req-200");
        assertThat(REQUEST_ID.isBound()).isFalse();
    }

    @Test
    void testKeyDerivationFunctionApi() throws Exception {
        // Java 25: Key Derivation Function (KDF) API (JEP 510)
        KDF hkdf = KDF.getInstance("HKDF-SHA256");
        byte[] ikm = "initial-key-material".getBytes(StandardCharsets.UTF_8);
        byte[] salt = "random-salt".getBytes(StandardCharsets.UTF_8);
        byte[] info = "app-context".getBytes(StandardCharsets.UTF_8);

        AlgorithmParameterSpec spec = HKDFParameterSpec.ofExtract()
                .addIKM(ikm)
                .addSalt(salt)
                .thenExpand(info, 32);

        SecretKey derivedKey = hkdf.deriveKey("AES", spec);
        byte[] derivedBytes = hkdf.deriveData(spec);

        assertThat(derivedKey.getAlgorithm()).isEqualTo("AES");
        assertThat(derivedKey.getEncoded()).hasSize(32).isEqualTo(derivedBytes);
    }

    @Test
    void testJava27RuntimeAndTls() throws Exception {
        // Java 27 runtime verification & TLS 1.3 availability (JEP 527)
        assertThat(Runtime.version().feature()).isEqualTo(27);

        String[] supportedProtocols = SSLContext.getDefault()
                .getSupportedSSLParameters()
                .getProtocols();
        assertThat(supportedProtocols).contains("TLSv1.3");
    }
}
