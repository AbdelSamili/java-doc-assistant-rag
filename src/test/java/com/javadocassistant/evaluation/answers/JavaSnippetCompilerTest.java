package com.javadocassistant.evaluation.answers;

import static org.assertj.core.api.Assertions.assertThat;

import com.javadocassistant.evaluation.answers.CompilationResult.FailureKind;
import com.javadocassistant.evaluation.answers.CompilationResult.Status;
import com.javadocassistant.evaluation.answers.CompilationResult.Wrapping;
import org.junit.jupiter.api.Test;

/** Compilation des exemples de code (extraits écrits pour le test). */
class JavaSnippetCompilerTest {

    private static final JavaSnippetCompiler COMPILER = new JavaSnippetCompiler();

    @Test
    void compilesACompleteClassAsIs() {
        var result = COMPILER.compile("""
                import java.util.List;

                public final class Basket {
                    private final List<String> items;

                    public Basket(List<String> items) {
                        this.items = List.copyOf(items);
                    }
                }
                """);

        assertThat(result.status()).isEqualTo(Status.COMPILED);
        assertThat(result.wrapping()).isEqualTo(Wrapping.AS_IS);
    }

    @Test
    void severalPublicTopLevelTypesCompileTogether() {
        var result = COMPILER.compile("""
                public interface Shape { double area(); }
                public record Square(double side) implements Shape {
                    public double area() { return side * side; }
                }
                """);

        assertThat(result.compiled()).isTrue();
    }

    @Test
    void wrapsMethodsInAClass() {
        var result = COMPILER.compile("""
                static int twice(int value) {
                    return value * 2;
                }
                """);

        assertThat(result.status()).isEqualTo(Status.COMPILED);
        assertThat(result.wrapping()).isEqualTo(Wrapping.MEMBERS);
    }

    @Test
    void wrapsStatementsInAMethodWithCommonImports() {
        var result = COMPILER.compile("""
                var names = new ArrayList<String>();
                names.add("tea");
                System.out.println(names.stream().map(String::toUpperCase).collect(Collectors.joining(",")));
                """);

        assertThat(result.status()).isEqualTo(Status.COMPILED);
        assertThat(result.wrapping()).isEqualTo(Wrapping.STATEMENTS);
    }

    @Test
    void acceptsATypeFollowedByStatements() {
        var result = COMPILER.compile("""
                record Point(int x, int y) {}
                var origin = new Point(0, 0);
                System.out.println(origin.x());
                """);

        assertThat(result.status()).isEqualTo(Status.COMPILED);
        assertThat(result.wrapping()).isEqualTo(Wrapping.STATEMENTS);
    }

    @Test
    void stripsAMarkdownFenceAndAPackage() {
        var result = COMPILER.compile("""
                ```java
                package demo.shop;

                class Cart {}
                ```""");

        assertThat(result.compiled()).isTrue();
    }

    @Test
    void reportsASyntaxError() {
        var result = COMPILER.compile("class Broken { void run() { int x = 1 } }");

        assertThat(result.status()).isEqualTo(Status.FAILED);
        assertThat(result.failure()).isEqualTo(FailureKind.SYNTAX);
        assertThat(result.diagnostics()).isNotEmpty();
    }

    @Test
    void reportsAMissingSymbol() {
        var result = COMPILER.compile("""
                class Kitchen {
                    Oven oven = new Oven();
                }
                """);

        assertThat(result.status()).isEqualTo(Status.FAILED);
        assertThat(result.failure()).isEqualTo(FailureKind.MISSING_SYMBOL);
    }

    @Test
    void publicTypeFollowedByUsageCompilesAsStatements() {
        var result = COMPILER.compile("""
                public enum Light {
                    RED, GREEN;
                    public Light next() { return this == RED ? GREEN : RED; }
                }

                // usage
                Light.RED.next();
                """);

        assertThat(result.status()).isEqualTo(Status.COMPILED);
        assertThat(result.wrapping()).isEqualTo(Wrapping.STATEMENTS);
    }

    @Test
    void methodUsingAnUndefinedFieldIsAFragmentNotASyntaxError() {
        // Dans une méthode, « public » est illégal (syntaxe) ; dans une classe, seul le champ manque.
        var result = COMPILER.compile("""
                public List<String> labels() {
                    return storedLabels.isEmpty() ? List.of() : new ArrayList<>(storedLabels);
                }
                """);

        assertThat(result.status()).isEqualTo(Status.FAILED);
        assertThat(result.wrapping()).isEqualTo(Wrapping.MEMBERS);
        assertThat(result.failure()).isEqualTo(FailureKind.MISSING_SYMBOL);
    }

    @Test
    void jdkTypeWithoutItsImportIsAMissingImport() {
        var result = COMPILER.compile("""
                class Pause {
                    void shortPause() {
                        LockSupport.parkNanos(1_000L);
                    }
                }
                """);

        assertThat(result.failure()).isEqualTo(FailureKind.MISSING_IMPORT);
    }

    @Test
    void readsTheMissingNameFromJavacMessages() {
        assertThat(JavaSnippetCompiler.missingName("cannot find symbol\n  symbol:   class Oven\n  location: class K"))
                .isEqualTo("Oven");
        assertThat(JavaSnippetCompiler.missingName("package MethodHandles does not exist")).isEqualTo("MethodHandles");
        assertThat(JdkTypes.exists("LockSupport")).isTrue();
        assertThat(JdkTypes.exists("Oven")).isFalse();
        assertThat(JdkTypes.exists("args")).isFalse();
    }

    @Test
    void blankCodeIsNoCode() {
        assertThat(COMPILER.compile("  ").status()).isEqualTo(Status.NO_CODE);
        assertThat(COMPILER.compile(null).status()).isEqualTo(Status.NO_CODE);
    }

    @Test
    void classifiesCompilerCodes() {
        assertThat(JavaSnippetCompiler.classify("compiler.err.expected")).isEqualTo(FailureKind.SYNTAX);
        assertThat(JavaSnippetCompiler.classify("compiler.err.cant.resolve.location")).isEqualTo(FailureKind.MISSING_SYMBOL);
        assertThat(JavaSnippetCompiler.classify("compiler.err.prob.found.req")).isEqualTo(FailureKind.OTHER);
    }
}
