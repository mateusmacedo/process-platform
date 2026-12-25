package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Broken;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Check;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;

/**
 * O primeiro problema de uma expressão: o erro de escrita, depois o primeiro
 * dado errado e, por fim, o primeiro aviso ({@code validation-data.ts}).
 */
record ExpressionFinding(Severity severity, String text) {

  private static final String STEPS = ExpressionEngine.STEPS_ROOT;
  private static final String INPUT = ExpressionEngine.INPUT_ROOT;
  private static final String FORM = ExpressionEngine.FORM_ROOT;
  private static final String STEP_DATA = STEPS + ".<bloco>.<dado>";

  static Optional<ExpressionFinding> of(ExpressionEngine engine,
      String expression, DataContext context) {
    return of(engine.check(expression),
        path -> ofReference(path, context));
  }

  /** {@code reference} confere cada dado lido, na ordem da expressão. */
  static Optional<ExpressionFinding> of(Check check,
      Function<List<String>, Optional<ExpressionFinding>> reference) {
    if (check instanceof Broken broken) {
      return error(withoutFinalPeriod(broken.message()));
    }
    Optional<ExpressionFinding> warning = Optional.empty();
    for (List<String> path : ((Checked) check).references()) {
      Optional<ExpressionFinding> finding = reference.apply(path);
      if (finding.isPresent() && finding.get().severity() == Severity.ERROR) {
        return finding;
      }
      if (warning.isEmpty()) {
        warning = finding;
      }
    }
    return warning;
  }

  /** O problema de um dado lido dos blocos ou das entradas do nível. */
  static Optional<ExpressionFinding> ofReference(List<String> path,
      DataContext context) {
    String root = path.get(0);
    if (STEPS.equals(root)) {
      return stepFinding(path, context);
    }
    if (INPUT.equals(root)) {
      return inputFinding(path, context);
    }
    if (FORM.equals(root)) {
      return error("\"" + FORM + "\" só existe na regra de exibição de um "
          + "campo; use " + STEP_DATA);
    }
    return error("\"" + root + "\" não é um dado conhecido; use "
        + STEP_DATA);
  }

  private static Optional<ExpressionFinding> inputFinding(List<String> path,
      DataContext context) {
    if (context.inputs() == null) {
      return error("\"" + INPUT + "\" só existe dentro de um subprocesso");
    }
    if (path.size() < 2) {
      return error("leia uma entrada como " + INPUT + ".<dado>");
    }
    String key = path.get(1);
    if (!context.inputs().contains(key)) {
      return error("o subprocesso não declara a entrada \"" + key + "\"");
    }
    return Optional.empty();
  }

  private static Optional<ExpressionFinding> stepFinding(List<String> path,
      DataContext context) {
    if (path.size() < 3) {
      return error("leia um dado como " + STEP_DATA);
    }
    String stepKey = path.get(1);
    String dataKey = path.get(2);
    Optional<OfferedStep> step = context.step(stepKey);
    if (step.isEmpty()) {
      return error("não existe bloco com a chave \"" + stepKey + "\"");
    }
    if (!step.get().offers(dataKey)) {
      return error("o bloco " + step.get().name() + " não tem o dado \""
          + dataKey + "\"");
    }
    boolean ordered = context.upstream() != null;
    if (ordered && !context.upstream().contains(step.get().nodeId())) {
      return Optional.of(new ExpressionFinding(Severity.WARNING,
          "o bloco " + step.get().name() + " pode não ter rodado antes"));
    }
    return Optional.empty();
  }

  static Optional<ExpressionFinding> error(String text) {
    return Optional.of(new ExpressionFinding(Severity.ERROR, text));
  }

  private static String withoutFinalPeriod(String message) {
    return message.endsWith(".")
        ? message.substring(0, message.length() - 1)
        : message;
  }
}
