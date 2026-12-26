package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * Calcula a apresentação da etapa: o assunto e a prioridade pelas expressões
 * do desenho, e as instruções e o resultado esperado como estão escritos.
 */
final class RunTaskPresentation {

  private final NodeData drawn;
  private final ExpressionEngine expressions;
  private final Scope scope;
  private final List<TaskPresentation.Problem> problems = new ArrayList<>();

  private RunTaskPresentation(NodeData drawn, ExpressionEngine expressions,
      Scope scope) {
    this.drawn = drawn;
    this.expressions = expressions;
    this.scope = scope;
  }

  static TaskPresentation of(RunStep step, ExpressionEngine expressions,
      Scope scope) {
    return new RunTaskPresentation(step.node().data(), expressions, scope)
        .computed();
  }

  private TaskPresentation computed() {
    Object subject = resultOf(NodeField.SUBJECT,
        TaskPresentation::subjectProblem);
    Object priority = resultOf(NodeField.PRIORITY,
        TaskPresentation::priorityProblem);
    return new TaskPresentation(
        subject == null ? null : subjectOf((String) subject),
        priority == null ? null : ((Double) priority).intValue(),
        writtenIn(NodeField.INSTRUCTIONS),
        writtenIn(NodeField.EXPECTED_RESULT), problems);
  }

  /** O resultado que serve ao campo, ou {@code null}, com o problema anotado. */
  private Object resultOf(NodeField field,
      Function<Object, Optional<String>> problemOf) {
    String expression = writtenIn(field);
    if (expression == null) {
      return null;
    }
    RunExpressions.Computed result = RunExpressions.value(expressions,
        expression, scope);
    Optional<String> problem = result.ok()
        ? problemOf.apply(result.value())
        : Optional.of(result.problem());
    if (problem.isPresent()) {
      problems.add(new TaskPresentation.Problem(field, problem.get()));
      return null;
    }
    return result.value();
  }

  private String writtenIn(NodeField field) {
    String text = drawn.text(field);
    return Names.isBlank(text) ? null : Names.trim(text);
  }

  /** NOTE: o corte não separa os dois {@code char} de um mesmo caractere. */
  private static String subjectOf(String result) {
    String subject = Names.trim(result);
    if (subject.length() <= TaskPresentation.MAX_SUBJECT) {
      return subject;
    }
    int end = TaskPresentation.MAX_SUBJECT;
    if (Character.isHighSurrogate(subject.charAt(end - 1))) {
      end--;
    }
    return Names.trim(subject.substring(0, end));
  }
}
