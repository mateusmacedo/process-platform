package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Broken;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Check;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * O primeiro problema de uma expressão: o erro de escrita, depois o primeiro
 * dado errado e, por fim, o primeiro aviso ({@code validation-data.ts}).
 */
record ExpressionFinding(Severity severity, String text, String code) {

  private static final String STEPS = ExpressionEngine.STEPS_ROOT;
  private static final String INPUT = ExpressionEngine.INPUT_ROOT;
  private static final String FORM = ExpressionEngine.FORM_ROOT;
  private static final String REPETITION = ExpressionEngine.REPETITION_ROOT;
  private static final String EXECUTION = ExpressionEngine.EXECUTION_ROOT;
  private static final String ANY_DATA = ".<dado>";
  private static final String STEP_DATA = STEPS + ".<bloco>" + ANY_DATA;
  private static final String CHOICE_OPTION = "choice-option";

  ExpressionFinding(Severity severity, String text) {
    this(severity, text, null);
  }

  /** A opção que não existe tem código próprio, qualquer que seja o lugar. */
  String codeOr(String usual) {
    return code == null ? usual : code;
  }

  /**
   * O problema de quem aponta só o bloco. A opção que falta aponta também o
   * item, para dois lugares do mesmo bloco não terem a mesma chave.
   */
  ValidationIssue issueOfNode(String usualCode, String nodeId, String itemId,
      String message) {
    ValidationIssue issue = code == null
        ? ValidationIssue.ofNode(usualCode, nodeId, message)
        : ValidationIssue.ofNodeItem(code, nodeId, itemId, message);
    return issue.withSeverity(severity);
  }

  static Optional<ExpressionFinding> of(ExpressionEngine engine,
      String expression, DataContext context) {
    return of(engine.check(expression),
        path -> ofReference(path, context), context.choices());
  }

  /**
   * O problema da expressão cujo resultado tem de servir a um campo.
   *
   * <p>
   * NOTE: a que não lê dado nenhum tem sempre o mesmo resultado, e
   * {@code problemOf} o confere aqui; o da que lê dado só se conhece na
   * execução.
   */
  static Optional<ExpressionFinding> ofResult(ExpressionEngine engine,
      String expression, DataContext context,
      Function<Object, Optional<String>> problemOf) {
    return isConstant(engine.check(expression))
        ? ofConstant(engine, expression, problemOf)
        : of(engine, expression, context);
  }

  private static boolean isConstant(Check check) {
    return check instanceof Checked checked && checked.references().isEmpty();
  }

  private static Optional<ExpressionFinding> ofConstant(
      ExpressionEngine engine, String expression,
      Function<Object, Optional<String>> problemOf) {
    return switch (engine.evaluate(expression, Scope.EMPTY)) {
      case Evaluated(Object value) ->
        problemOf.apply(value).flatMap(ExpressionFinding::error);
      case NotEvaluated(String problem) ->
        of(new Broken(problem, 0), path -> Optional.empty());
    };
  }

  /** {@code reference} confere cada dado lido, na ordem da expressão. */
  static Optional<ExpressionFinding> of(Check check,
      Function<List<String>, Optional<ExpressionFinding>> reference) {
    return of(check, reference, ChoiceOptions.none());
  }

  static Optional<ExpressionFinding> of(Check check,
      Function<List<String>, Optional<ExpressionFinding>> reference,
      ChoiceOptions choices) {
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
    Optional<ExpressionFinding> missing = choices
        .problemIn(((Checked) check).comparisons())
        .map(problem -> new ExpressionFinding(Severity.ERROR, problem,
            CHOICE_OPTION));
    return missing.isPresent() ? missing : warning;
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
    if (REPETITION.equals(root)) {
      return repetitionFinding(path, context);
    }
    if (EXECUTION.equals(root)) {
      return executionFinding(path, context);
    }
    return error("\"" + root + "\" não é um dado conhecido; use "
        + STEP_DATA);
  }

  /**
   * WHY: o processo não declara o que recebe, e só a chamada sabe o que manda.
   * Na raiz a leitura é aviso; no desenho chamado, com as entradas do bloco à
   * mão, a que falta é erro.
   */
  private static Optional<ExpressionFinding> inputFinding(List<String> path,
      DataContext context) {
    if (path.size() < 2) {
      return error("leia uma entrada como " + INPUT + ANY_DATA);
    }
    String key = path.get(1);
    if (context.inputs() == null) {
      return Optional.of(new ExpressionFinding(Severity.WARNING,
          "a entrada \"" + key + "\" só chega quando outro processo chama "
              + "este"));
    }
    if (!context.inputs().contains(key)) {
      return error("o subprocesso não declara a entrada \"" + key + "\"");
    }
    return Optional.empty();
  }

  private static Optional<ExpressionFinding> repetitionFinding(
      List<String> path, DataContext context) {
    if (context.repetition() == null) {
      return error("\"" + REPETITION
          + "\" só existe dentro de um bloco que repete");
    }
    if (path.size() < 2) {
      return error("leia um dado da repetição como " + REPETITION + ANY_DATA);
    }
    String key = path.get(1);
    if (!context.repetition().contains(key)) {
      return error("a repetição não tem o dado \"" + key + "\"; use "
          + String.join(", ", context.repetition()));
    }
    return Optional.empty();
  }

  private static Optional<ExpressionFinding> executionFinding(
      List<String> path, DataContext context) {
    if (context.execution() == null) {
      return error("\"" + EXECUTION
          + "\" só existe na escolha de quem recebe a tarefa");
    }
    if (path.size() < 2) {
      return error("leia um dado da execução como " + EXECUTION + ANY_DATA);
    }
    String key = path.get(1);
    if (!context.execution().contains(key)) {
      return error("a execução não tem o dado \"" + key + "\"; use "
          + String.join(", ", context.execution()));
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
      return missingData(step.get(), dataKey);
    }
    Optional<String> unknown = step.get()
        .unknownWithin(path.subList(2, path.size()));
    if (unknown.isPresent()) {
      return missingData(step.get(), unknown.get());
    }
    boolean ordered = context.upstream() != null;
    if (ordered && !context.upstream().contains(step.get().nodeId())) {
      return Optional.of(new ExpressionFinding(Severity.WARNING,
          "o bloco " + step.get().name() + " pode não ter rodado antes"));
    }
    return Optional.empty();
  }

  private static Optional<ExpressionFinding> missingData(OfferedStep step,
      String data) {
    return error("o bloco " + step.name() + " não tem o dado \"" + data
        + "\"");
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
