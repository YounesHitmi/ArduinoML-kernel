package io.github.mosser.arduinoml.externals.antlr;

import io.github.mosser.arduinoml.externals.antlr.grammar.ArduinomlLexer;
import io.github.mosser.arduinoml.externals.antlr.grammar.ArduinomlParser;
import io.github.mosser.arduinoml.kernel.App;
import io.github.mosser.arduinoml.kernel.generator.ToWiring;
import io.github.mosser.arduinoml.kernel.validation.Diagnostic;
import io.github.mosser.arduinoml.kernel.validation.ModelValidator;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.antlr.v4.runtime.tree.ParseTreeWalker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The whole compilation chain of the external DSL:
 * source text -> parse tree (syntax errors) -> model (name errors) -> validation -> Arduino code.
 *
 * Each step only runs if the previous one succeeded, so that a single mistake does not produce
 * a cascade of confusing messages. No code is generated as soon as an error is found.
 */
public class Compiler {

    /** Outcome of a compilation: either some code, or the reasons why there is none. */
    public static class Result {
        private final List<String> errors;
        private final List<Diagnostic> diagnostics;
        private final String code;

        Result(List<String> errors, List<Diagnostic> diagnostics, String code) {
            this.errors = errors;
            this.diagnostics = diagnostics;
            this.code = code;
        }

        /** Syntax and name errors, as "line L:C message". */
        public List<String> getErrors() { return errors; }

        /** Validation errors and warnings (only computed when there is no syntax or name error). */
        public List<Diagnostic> getDiagnostics() { return diagnostics; }

        /** The generated code, or null if the model contains an error. */
        public String getCode() { return code; }

        public boolean succeeded() { return code != null; }
    }

    public static Result compile(CharStream input) {
        ModelBuilder builder = new ModelBuilder();
        try {
            ArduinomlLexer lexer = new ArduinomlLexer(input);
            lexer.removeErrorListeners();
            lexer.addErrorListener(new StopErrorListener());

            ArduinomlParser parser = new ArduinomlParser(new CommonTokenStream(lexer));
            parser.removeErrorListeners();
            parser.addErrorListener(new StopErrorListener());

            new ParseTreeWalker().walk(builder, parser.root()); // parser.root() is the entry point of the grammar
        } catch (ParseCancellationException e) {
            return new Result(Collections.singletonList(e.getMessage()), Collections.<Diagnostic>emptyList(), null);
        }

        if (!builder.getErrors().isEmpty()) {
            return new Result(new ArrayList<>(builder.getErrors()), Collections.<Diagnostic>emptyList(), null);
        }

        App app = builder.retrieve();
        List<Diagnostic> diagnostics = ModelValidator.validate(app);
        if (ModelValidator.hasErrors(diagnostics)) {
            return new Result(Collections.<String>emptyList(), diagnostics, null);
        }

        ToWiring generator = new ToWiring();
        app.accept(generator);
        return new Result(Collections.<String>emptyList(), diagnostics, generator.getResult().toString());
    }
}
