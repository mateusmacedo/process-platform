package dev.playground.process.graph.domain.model;

import dev.playground.process.graph.domain.port.out.ExpressionEngine.Scope;
import dev.playground.process.graph.domain.port.out.ExpressionEngine;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * As fichas da execução em andamento, na ordem em que pararam, cada uma com
 * a etapa e o que a etapa aceita ({@code engine-active.ts}), e os valores
 * com que os campos começam ({@code field-initials.ts}). A execução
 * concluída não tem etapa aberta; a ficha fora do processo fica de fora.
 * A simulação e o workflow do {@code run} leem as etapas abertas daqui
 * (ADR 0039).
 */
public final class RunOpenSteps {

  private RunOpenSteps() {
  }

  public static List<RunOpenStep> of(RunLevel plan, RunState state,
      ExpressionEngine expressions) {
    List<RunOpenStep> open = new ArrayList<>();
    if (state.status() != RunState.Status.RUNNING) {
      return open;
    }
    for (RunToken token : state.tokens()) {
      List<RunPlace> trail = trailOf(plan, token.ref());
      if (!trail.isEmpty()) {
        open.add(describe(token, trail, state, expressions));
      }
    }
    return open;
  }

  /** Os lugares do caminho até a etapa, ou nenhum fora do processo. */
  private static List<RunPlace> trailOf(RunLevel plan, String ref) {
    List<RunPlace> trail = new ArrayList<>();
    RunLevel level = plan;
    String scope = null;
    for (String id : ref.split(RunRefs.SEPARATOR, -1)) {
      RunPlace place = level == null ? null : RunPlace.in(level, scope, id);
      if (place == null) {
        return List.of();
      }
      trail.add(place);
      level = place.step().inner();
      scope = place.ref();
    }
    return trail;
  }

  private static RunOpenStep describe(RunToken token, List<RunPlace> trail,
      RunState state, ExpressionEngine expressions) {
    RunPlace place = trail.get(trail.size() - 1);
    RunStep step = place.step();
    List<String> within = new ArrayList<>();
    for (RunPlace owner : trail.subList(0, trail.size() - 1)) {
      within.add(owner.step().name());
    }
    if (token.state() == RunToken.State.WAITING) {
      return new RunOpenStep(token.id(), place.ref(), step.kind(),
          step.name(), within, token.state(), null, null, List.of(), false,
          List.of(), List.of(), Map.of(), step.role(), step.assignee(),
          RunOpenStep.Times.NONE);
    }
    boolean pending = token.state() == RunToken.State.PENDING;
    RunStep.Resolution resolution = pending ? step.resolution() : null;
    Map<String, Object> initial = pending
        ? initialValues(place, state, expressions)
        : Map.of();
    return new RunOpenStep(token.id(), place.ref(), step.kind(), step.name(),
        within, token.state(), pending ? step.waiting() : null, resolution,
        choicesOf(step, resolution), step.allowsManyChoices(),
        step.boundaries(), step.fields(), initial, step.role(),
        step.assignee(),
        new RunOpenStep.Times(step.dueIn(), step.deadline(), step.duration(),
            step.until()));
  }

  private static List<RunOpenStep.Choice> choicesOf(RunStep step,
      RunStep.Resolution resolution) {
    List<RunOpenStep.Choice> choices = new ArrayList<>();
    if (resolution != RunStep.Resolution.CHOOSE) {
      return choices;
    }
    for (RunStep.Exit exit : step.choices()) {
      choices.add(new RunOpenStep.Choice(exit.id(), exit.name()));
    }
    return choices;
  }

  /**
   * Os valores calculados pela expressão de cada campo, pelo id. O campo sem
   * expressão, o que não pôde ser calculado e o valor que não serve ao tipo
   * ficam de fora: a pessoa preenche.
   */
  private static Map<String, Object> initialValues(RunPlace place,
      RunState state, ExpressionEngine expressions) {
    Map<String, Object> values = new LinkedHashMap<>();
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        state.data());
    for (StepField field : place.step().fields()) {
      if (field.initial() == null) {
        continue;
      }
      RunExpressions.Computed result = RunExpressions.value(expressions,
          field.initial(), scope);
      Object value = result.ok() ? formValue(field, result.value()) : null;
      if (value != null) {
        values.put(field.id(), value);
      }
    }
    return values;
  }

  /** O valor na forma que o campo da tela espera, ou {@code null}. */
  private static Object formValue(StepField field, Object value) {
    if (RunFieldValues.CHECKBOX.equals(field.type())) {
      return value instanceof Boolean ? value : null;
    }
    if (value instanceof Boolean) {
      return null;
    }
    String text = value instanceof Double number
        ? RunNumbers.text(number)
        : Names.trim((String) value);
    if (text.isEmpty()) {
      return null;
    }
    return accepts(field, text) ? text : null;
  }

  private static boolean accepts(StepField field, String text) {
    return switch (field.type()) {
      case RunFieldValues.NUMBER -> RunFieldValues.isNumber(text);
      case RunFieldValues.DATE -> RunFieldValues.isDateText(text);
      case StepField.CHOICE -> field.options().contains(text);
      default -> true;
    };
  }
}
