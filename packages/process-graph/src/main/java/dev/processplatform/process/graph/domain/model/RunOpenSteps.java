package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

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
        open.add(describe(token, trail, state, expressions,
            plan.semantics().boundaryTimersFire()));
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
      RunState state, ExpressionEngine expressions, boolean clocked) {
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
          RunOpenStep.Times.NONE, null, null, candidatesOf(place));
    }
    boolean pending = token.state() == RunToken.State.PENDING;
    RunStep.Resolution resolution = pending ? step.resolution() : null;
    Map<String, Object> initial = pending
        ? initialValues(place, token, state, expressions)
        : Map.of();
    return new RunOpenStep(token.id(), place.ref(), step.kind(), step.name(),
        within, token.state(), pending ? waitingOf(step, state, token) : null,
        resolution, choicesOf(step, resolution), step.allowsManyChoices(),
        raisable(step, token, clocked), step.formFields(), initial,
        step.role(), step.assignee(),
        new RunOpenStep.Times(step.dueIn(), step.deadline(), step.duration(),
            step.until(), RunStepClocks.armed(state, token).orElse(null)),
        itemOf(state, place.ref(), token.id()), step.eventName(),
        candidatesOf(place, state, token),
        StepInstance.of(state.collections().get(place.ref()), token.id()),
        clocksOf(state, step, token));
  }

  private static RunStep.Waiting waitingOf(RunStep step, RunState state,
      RunToken token) {
    return RunStepClocks.leftToPerson(step, state, token)
        ? RunStep.Waiting.PERSON
        : step.waiting();
  }

  /**
   * Os candidatos da etapa, ou {@code null} quando ela não os usa; na que se
   * repete por candidato, só o da instância da ficha.
   */
  private static StepCandidates candidatesOf(RunPlace place, RunState state,
      RunToken token) {
    RunCollection collection = state.collections().get(place.ref());
    if (collection != null && collection.isPerCandidate()
        && collection.indexOf(token.id()) != null) {
      return new StepCandidates(List.of(place.step().candidates().all()
          .get(collection.indexOf(token.id()))));
    }
    return candidatesOf(place);
  }

  private static StepCandidates candidatesOf(RunPlace place) {
    return place.level().semantics().opensTasksToCandidates()
        ? place.step().candidates()
        : null;
  }

  /**
   * As exceções que uma pessoa pode acionar. Na semântica em que o relógio da
   * borda dispara, as de erro e de escalação; nas anteriores, a que não tem
   * definição de evento. A ficha falha não aciona nenhuma.
   */
  private static List<RunStep.Boundary> raisable(RunStep step, RunToken token,
      boolean clocked) {
    if (token.state() == RunToken.State.FAILED) {
      return List.of();
    }
    return step.boundaries().stream()
        .filter(boundary -> clocked
            ? boundary.raisedByPerson()
            : !boundary.thrownOnly())
        .toList();
  }

  /** As bordas da etapa com o relógio armado nesta ativação. */
  private static List<RunOpenStep.BoundaryTimer> clocksOf(RunState state,
      RunStep step, RunToken token) {
    List<RunOpenStep.BoundaryTimer> clocks = new ArrayList<>();
    for (RunBoundaryTimer armed : state.boundaryTimers()) {
      RunStep.Boundary boundary = step.boundary(armed.exception());
      if (boundary != null && armed.isOf(token, boundary.id())) {
        clocks.add(new RunOpenStep.BoundaryTimer(boundary.id(),
            boundary.name(), boundary.interrupting(), armed.timer()));
      }
    }
    return clocks;
  }

  /** O item do "para cada" que a ficha conclui, ou {@code null}. */
  private static RunOpenStep.Item itemOf(RunState state, String ref,
      String tokenId) {
    RunCollection collection = state.collections().get(ref);
    Integer index = collection == null ? null : collection.indexOf(tokenId);
    if (index == null || collection.repetition() != null) {
      return null;
    }
    return new RunOpenStep.Item(index, collection.items().get(index));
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
      RunToken token, RunState state, ExpressionEngine expressions) {
    Map<String, Object> values = new LinkedHashMap<>();
    Scope scope = RepetitionScope.within(
        RunExpressions.scopeOf(place.level(), place.scope(), state.data()),
        state.collections().get(place.ref()), token.id());
    for (StepField field : place.step().fields()) {
      if (field.initial() == null) {
        continue;
      }
      RunExpressions.Computed result = field.isList()
          ? RunExpressions.items(expressions, field.initial(), scope)
          : RunExpressions.value(expressions, field.initial(), scope);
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
    if (field.isList()) {
      List<String> texts = listValue(field, (List<?>) value);
      return texts.isEmpty() ? null : texts;
    }
    if (value instanceof Boolean) {
      return null;
    }
    return textValue(field.type(), field.options(), value);
  }

  /**
   * A lista como a tela a espera: o texto de cada item, como no campo
   * simples. A lista vazia, a que passa do limite e a que tem um item fora do
   * tipo ficam de fora inteiras: voltam vazias.
   *
   * <p>
   * NOTE: o campo de lista chega do {@link RunCompiler} sempre com um tipo de
   * item conhecido.
   */
  private static List<String> listValue(StepField field, List<?> items) {
    if (items.isEmpty() || items.size() > StepField.MAX_ITEMS) {
      return List.of();
    }
    List<String> texts = new ArrayList<>();
    for (Object item : items) {
      String text = textValue(field.itemType(), null, item);
      if (text == null) {
        return List.of();
      }
      texts.add(text);
    }
    return List.copyOf(texts);
  }

  /** O texto de um número ou de um texto que o tipo aceita, ou {@code null}. */
  private static String textValue(String type, List<String> options,
      Object value) {
    String text = value instanceof Double number
        ? RunNumbers.text(number)
        : Names.trim((String) value);
    if (text.isEmpty()) {
      return null;
    }
    return accepts(type, options, text) ? text : null;
  }

  private static boolean accepts(String type, List<String> options,
      String text) {
    return switch (type) {
      case RunFieldValues.NUMBER -> RunFieldValues.isNumber(text);
      case RunFieldValues.DATE -> RunFieldValues.isDateText(text);
      case StepField.CHOICE -> options.contains(text);
      default -> true;
    };
  }
}
