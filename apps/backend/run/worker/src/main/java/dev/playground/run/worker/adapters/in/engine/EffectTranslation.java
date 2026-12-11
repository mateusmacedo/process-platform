package dev.playground.run.worker.adapters.in.engine;

import dev.playground.run.core.domain.model.ActivationId;
import dev.playground.run.core.domain.model.Closing;
import dev.playground.run.core.domain.model.EngineState;
import dev.playground.run.core.domain.model.InterpreterEffect;
import dev.playground.run.core.domain.model.MilestoneResult;
import dev.playground.run.core.domain.model.Outcome;
import dev.playground.run.core.domain.model.StepStates;
import dev.playground.run.core.domain.model.TaskForm;
import dev.playground.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.playground.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.playground.run.worker.adapters.in.engine.EffectView.FormView;
import dev.playground.run.worker.adapters.in.engine.EffectView.OptionView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * O que o workflow manda projetar, na língua do {@code run-core}: os efeitos
 * do passo, o estado e os dados de cada etapa e o estado do motor.
 */
final class EffectTranslation {

  private EffectTranslation() {
  }

  static List<InterpreterEffect> effectsOf(List<EffectView> views) {
    List<InterpreterEffect> effects = new ArrayList<>();
    for (EffectView view : views) {
      effects.add(effectOf(view));
    }
    return effects;
  }

  /** Sem o estado das etapas (o workflow anterior a ele), nada a guardar. */
  static Optional<StepStates> stepsOf(StepStatesView view) {
    if (view == null) {
      return Optional.empty();
    }
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    for (Map.Entry<String, String> entry : view.states().entrySet()) {
      states.put(entry.getKey(), byValue(StepStates.State.values(),
          StepStates.State::value, entry.getValue()));
    }
    Map<String, StepStates.StepData> data = new LinkedHashMap<>();
    for (Map.Entry<String, StepStatesView.StepDataView> entry : view.data()
        .entrySet()) {
      StepStatesView.StepDataView stepData = entry.getValue();
      data.put(entry.getKey(), new StepStates.StepData(stepData.values(),
          Optional.ofNullable(stepData.exit()),
          Optional.ofNullable(stepData.note()), stepData.inputs()));
    }
    return Optional.of(new StepStates(states, view.takenExits(), data));
  }

  static EngineState stateOf(EngineResult result) {
    return switch (result.state()) {
      case EngineResult.PAUSED -> new EngineState.Paused();
      case EngineResult.RUNNING -> new EngineState.Running();
      case EngineResult.CLOSED -> new EngineState.Closed(
          byValue(Closing.Cause.values(), Closing.Cause::value,
              result.closingCause()),
          Optional.empty(), Optional.ofNullable(result.reason()));
      default -> throw new IllegalArgumentException(
          "estado do motor desconhecido: " + result.state());
    };
  }

  private static InterpreterEffect effectOf(EffectView view) {
    return switch (view) {
      case EffectView.StepOpened opened -> new InterpreterEffect.StepOpened(
          new ActivationId(opened.activation()), opened.step(),
          opened.stepName(), formOf(opened.form()));
      case EffectView.DecisionTaken taken ->
        new InterpreterEffect.DecisionTaken(
            Optional.ofNullable(taken.activation()).map(ActivationId::new),
            taken.step(), taken.stepName(), taken.exits());
      case EffectView.MilestoneReached reached ->
        new InterpreterEffect.MilestoneReached(
            new ActivationId(reached.activation()), reached.step(),
            reached.stepName(), reached.milestone());
      case EffectView.MilestoneSettled settled ->
        new InterpreterEffect.MilestoneSettled(
            new ActivationId(settled.activation()),
            new MilestoneResult(settled.milestone(),
                byValue(MilestoneResult.Result.values(),
                    MilestoneResult.Result::value, settled.result()),
                settled.columnId(), Optional.ofNullable(settled.reason())));
      case EffectView.StepWithdrawn withdrawn ->
        new InterpreterEffect.StepWithdrawn(
            new ActivationId(withdrawn.activation()), withdrawn.step(),
            withdrawn.stepName(),
            byValue(InterpreterEffect.StepWithdrawn.Reason.values(),
                InterpreterEffect.StepWithdrawn.Reason::value,
                withdrawn.reason()));
      case EffectView.Finished finished -> new InterpreterEffect.Finished(
          new Outcome(byValue(Outcome.Kind.values(), Outcome.Kind::value,
              finished.outcomeKind()), finished.outcomeLabel()));
    };
  }

  private static TaskForm formOf(FormView form) {
    List<TaskForm.Option> choices = optionsOf(form.choices());
    List<TaskForm.ExceptionOption> exceptions = exceptionsOf(
        form.exceptions());
    List<TaskForm.FormField> fields = new ArrayList<>();
    for (FieldView field : form.fields()) {
      fields.add(new TaskForm.FormField(field.id(), field.label(),
          byValue(TaskForm.FieldType.values(), TaskForm.FieldType::value,
              field.type()),
          field.required(), field.options()));
    }
    return new TaskForm(
        byValue(TaskForm.StepKind.values(), TaskForm.StepKind::value,
            form.kind()),
        byValue(TaskForm.Resolution.values(), TaskForm.Resolution::value,
            form.resolution()),
        choices, exceptions, fields, form.initialValues());
  }

  private static List<TaskForm.Option> optionsOf(List<OptionView> views) {
    List<TaskForm.Option> options = new ArrayList<>();
    for (OptionView view : views) {
      options.add(new TaskForm.Option(view.id(), view.name()));
    }
    return options;
  }

  private static List<TaskForm.ExceptionOption> exceptionsOf(
      List<ExceptionView> views) {
    List<TaskForm.ExceptionOption> exceptions = new ArrayList<>();
    for (ExceptionView view : views) {
      exceptions.add(new TaskForm.ExceptionOption(view.id(), view.name(),
          view.interrupting()));
    }
    return exceptions;
  }

  private static <E> E byValue(E[] values, Function<E, String> valueOf,
      String value) {
    for (E candidate : values) {
      if (valueOf.apply(candidate).equals(value)) {
        return candidate;
      }
    }
    throw new IllegalArgumentException("valor desconhecido: " + value);
  }
}
