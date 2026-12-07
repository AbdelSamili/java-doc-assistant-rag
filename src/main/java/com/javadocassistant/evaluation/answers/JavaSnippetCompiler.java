package com.javadocassistant.evaluation.answers;

import com.javadocassistant.evaluation.answers.CompilationResult.FailureKind;
import com.javadocassistant.evaluation.answers.CompilationResult.Status;
import com.javadocassistant.evaluation.answers.CompilationResult.Wrapping;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;

/**
 * Compile l'exemple de code d'une réponse avec le compilateur du JDK ({@code javax.tools}), en mémoire.
 *
 * <p>L'extrait est essayé tel quel s'il déclare un type de premier niveau, puis comme membres d'une classe,
 * puis comme instructions d'une méthode ; la première enveloppe qui compile l'emporte. Si aucune ne compile,
 * l'essai qui a le moins d'erreurs est rapporté. Les lignes {@code import} sont remontées en tête, des imports
 * courants sont ajoutés, et le modificateur {@code public} des types de premier niveau est retiré (un exemple
 * montre souvent plusieurs classes publiques comme si elles étaient dans des fichiers séparés).
 */
public final class JavaSnippetCompiler {

    static final String WRAPPER_CLASS = "EvalSnippet";

    private static final List<String> DEFAULT_IMPORTS = List.of("java.util.*", "java.util.function.*",
            "java.util.stream.*", "java.util.concurrent.*", "java.io.*", "java.nio.file.*", "java.time.*");

    private static final Pattern IMPORT = Pattern.compile("^\\s*import\\s+(static\\s+)?[\\w.]+(\\.\\*)?\\s*;\\s*$");
    private static final Pattern PACKAGE = Pattern.compile("^\\s*package\\s+[\\w.]+\\s*;\\s*$");
    private static final String TYPE_MODIFIERS = "(?:(?:final|abstract|sealed|non-sealed|strictfp)\\s+)*";
    private static final Pattern TOP_LEVEL_TYPE = Pattern.compile(
            "(?m)^(?:@\\w+(?:\\([^)]*\\))?\\s+)*(?:public\\s+)?" + TYPE_MODIFIERS + "(?:class|record|interface|enum|@interface)\\s+\\w+");
    private static final Pattern PUBLIC_TOP_LEVEL = Pattern.compile(
            "(?m)^((?:@\\w+(?:\\([^)]*\\))?\\s+)*)public\\s+(?=" + TYPE_MODIFIERS + "(?:class|record|interface|enum|@interface)\\s)");

    private static final List<String> SYNTAX_CODES = List.of("compiler.err.expected", "compiler.err.illegal.start",
            "compiler.err.premature.eof", "compiler.err.not.stmt", "compiler.err.orphaned", "compiler.err.else.without.if",
            "compiler.err.unclosed", "compiler.err.illegal.char", "compiler.err.invalid.meth.decl");
    private static final List<String> MISSING_SYMBOL_CODES = List.of("compiler.err.cant.resolve",
            "compiler.err.doesnt.exist", "compiler.err.cant.apply.symbol");

    private final JavaCompiler compiler;
    private final String release;

    public JavaSnippetCompiler() {
        this("21");
    }

    /** @param release version de Java visée ({@code --release}) */
    public JavaSnippetCompiler(String release) {
        this.compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("Compilateur Java absent : lancer l'évaluation avec un JDK, pas un JRE");
        }
        this.release = release;
    }

    public CompilationResult compile(String codeExample) {
        var code = stripCodeFence(codeExample == null ? "" : codeExample.strip());
        if (code.isBlank()) {
            return CompilationResult.noCode();
        }
        var imports = new ArrayList<String>();
        var body = new StringBuilder();
        for (String line : code.split("\\R")) {
            if (IMPORT.matcher(line).matches()) {
                imports.add(line.strip());
            } else if (!PACKAGE.matcher(line).matches()) {
                body.append(line).append('\n');
            }
        }
        var header = header(imports);
        var attempts = new ArrayList<Attempt>();
        var wrappings = TOP_LEVEL_TYPE.matcher(body).find()
                ? List.of(Wrapping.AS_IS, Wrapping.MEMBERS, Wrapping.STATEMENTS)
                : List.of(Wrapping.MEMBERS, Wrapping.STATEMENTS);
        for (Wrapping wrapping : wrappings) {
            var attempt = attempt(wrapping, header + wrap(wrapping, body.toString()));
            if (attempt.errors().isEmpty()) {
                return new CompilationResult(Status.COMPILED, wrapping, null, List.of());
            }
            attempts.add(attempt);
        }
        var best = attempts.stream().min(Comparator.comparingInt(a -> a.errors().size())).orElseThrow();
        var lines = best.errors().stream()
                .map(d -> d.getLineNumber() + " : " + d.getCode() + " : " + d.getMessage(Locale.ROOT))
                .toList();
        return new CompilationResult(Status.FAILED, best.wrapping(), classify(best.errors().getFirst().getCode()),
                lines);
    }

    static String stripCodeFence(String text) {
        if (!text.startsWith("```")) {
            return text;
        }
        int firstLineEnd = text.indexOf('\n');
        int closing = text.lastIndexOf("```");
        return firstLineEnd < 0 || closing <= firstLineEnd ? "" : text.substring(firstLineEnd + 1, closing).strip();
    }

    static FailureKind classify(String code) {
        if (SYNTAX_CODES.stream().anyMatch(code::startsWith)) {
            return FailureKind.SYNTAX;
        }
        if (MISSING_SYMBOL_CODES.stream().anyMatch(code::startsWith)) {
            return FailureKind.MISSING_SYMBOL;
        }
        return FailureKind.OTHER;
    }

    private static String header(List<String> imports) {
        var text = new StringBuilder();
        DEFAULT_IMPORTS.forEach(name -> text.append("import ").append(name).append(";\n"));
        imports.forEach(line -> text.append(line).append('\n'));
        return text.toString();
    }

    private static String wrap(Wrapping wrapping, String body) {
        return switch (wrapping) {
            case AS_IS -> PUBLIC_TOP_LEVEL.matcher(body).replaceAll("$1");
            case MEMBERS -> "class " + WRAPPER_CLASS + " {\n" + body + "\n}\n";
            case STATEMENTS -> "class " + WRAPPER_CLASS + " {\nvoid run() throws Exception {\n" + body + "\n}\n}\n";
        };
    }

    private Attempt attempt(Wrapping wrapping, String source) {
        Path output;
        try {
            output = Files.createTempDirectory("snippet-");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        try {
            var diagnostics = new DiagnosticCollector<JavaFileObject>();
            var options = List.of("--release", release, "-proc:none", "-Xlint:none", "-implicit:none",
                    "-d", output.toString());
            var task = compiler.getTask(null, null, diagnostics, options, null, List.of(new Source(source)));
            task.call();
            var errors = diagnostics.getDiagnostics().stream()
                    .filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
                    .<Diagnostic<?>>map(d -> d)
                    .toList();
            return new Attempt(wrapping, errors);
        } finally {
            deleteQuietly(output);
        }
    }

    private static void deleteQuietly(Path directory) {
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
            // dossier temporaire : le système le nettoiera
        }
    }

    private record Attempt(Wrapping wrapping, List<Diagnostic<?>> errors) {
    }

    /** Source en mémoire ; le nom de fichier est libre puisqu'aucun type de premier niveau n'est public. */
    private static final class Source extends SimpleJavaFileObject {

        private final String code;

        Source(String code) {
            super(URI.create("string:///" + WRAPPER_CLASS + ".java"), Kind.SOURCE);
            this.code = code;
        }

        @Override
        public CharSequence getCharContent(boolean ignoreEncodingErrors) {
            return code;
        }
    }
}
