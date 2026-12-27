package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.CandidateGap;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.IncidentId;
import dev.processplatform.run.core.domain.model.InterpreterEffect;
import dev.processplatform.run.core.domain.model.MilestoneResult;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ResolutionKind;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalListener;
import dev.processplatform.run.core.domain.model.SignalSubscription;
import dev.processplatform.run.core.domain.model.StepStates;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.TimerFiring;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.AssigneeView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.ExceptionView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FieldView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.OptionView;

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
          Optional.ofNullable(stepData.note()), stepData.inputs(),
          stepData.uncheckedFields()));
    }
    Map<String, StepStates.Progress> progress = new LinkedHashMap<>();
    view.progress().forEach((step, counted) -> progress.put(step,
        new StepStates.Progress(counted.done(), counted.total())));
    return Optional.of(
        new StepStates(states, view.takenExits(), data, progress));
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
      case EffectView.StepOpened(var activation, var step, var stepName, var form, var assignee, var dueAt, var candidates) ->
        new InterpreterEffect.StepOpened(new ActivationId(activation), step,
            stepName, formOf(form), assigneeOf(assignee),
            Optional.ofNullable(dueAt).map(Instant::parse),
            Optional.ofNullable(candidates)
                .map(EffectTranslation::candidatesOf));
      case EffectView.CandidatesUnresolved(var activation, var step, var stepName, var gaps) ->
        new InterpreterEffect.CandidatesUnresolved(
            new ActivationId(activation), step, stepName,
            gaps.stream().map(EffectTranslation::gapOf).toList());
      case EffectView.TimerStarted(var activation, var step, var stepName, var dueAt) ->
        new InterpreterEffect.TimerStarted(new ActivationId(activation), step,
            stepName, Instant.parse(dueAt));
      case EffectView.SignalWaitStarted(var activation, var step, var stepName, var eventName, var dueAt) ->
        new InterpreterEffect.SignalWaitStarted(new ActivationId(activation),
            step, stepName, Optional.ofNullable(eventName),
            Optional.ofNullable(dueAt).map(Instant::parse));
      case EffectView.DecisionTaken(var activation, var step, var stepName, var exits, var firing) ->
        new InterpreterEffect.DecisionTaken(
            Optional.ofNullable(activation).map(ActivationId::new), step,
            stepName, exits,
            Optional.ofNullable(firing).map(EffectTranslation::firingOf));
      case EffectView.MilestoneReached(var activation, var step, var stepName, var milestone) ->
        new InterpreterEffect.MilestoneReached(new ActivationId(activation),
            step, stepName, milestone);
      case EffectView.MilestoneSettled(var activation, var milestone, var result, var columnId, var reason) ->
        new InterpreterEffect.MilestoneSettled(new ActivationId(activation),
            new MilestoneResult(milestone,
                byValue(MilestoneResult.Result.values(),
                    MilestoneResult.Result::value, result),
                columnId, Optional.ofNullable(reason)));
      case EffectView.StepWithdrawn(var activation, var step, var stepName, var reason) ->
        new InterpreterEffect.StepWithdrawn(new ActivationId(activation),
            step, stepName,
            byValue(InterpreterEffect.StepWithdrawn.Reason.values(),
                InterpreterEffect.StepWithdrawn.Reason::value, reason));
      case EffectView.IncidentOpened(var activation, var incident, var step, var stepName, var cause, var milestone, var form, var detail, var acceptsFailure) ->
        new InterpreterEffect.IncidentOpened(new IncidentId(incident),
            new ActivationId(activation), step, stepName,
            byValue(Incident.Cause.values(), Incident.Cause::value, cause),
            Optional.ofNullable(milestone),
            Optional.ofNullable(form).map(EffectTranslation::formOf),
            Optional.ofNullable(detail).map(EffectTranslation::detailOf),
            acceptsFailure);
      case EffectView.ErrorView about -> errorOf(about);
      case EffectView.EscalationView about -> escalationOf(about);
      case EffectView.IncidentResolved(var activation, var incident, var kind) ->
        new InterpreterEffect.IncidentResolved(new IncidentId(incident),
            new ActivationId(activation),
            byValue(ResolutionKind.values(), ResolutionKind::value, kind));
      case EffectView.IncidentWithdrawn(var activation, var incident, var reason) ->
        new InterpreterEffect.IncidentWithdrawn(new IncidentId(incident),
            new ActivationId(activation),
            byValue(InterpreterEffect.StepWithdrawn.Reason.values(),
                InterpreterEffect.StepWithdrawn.Reason::value, reason));
      case EffectView.ChildStarted(var activation, var step, var stepName, var childRunId, var processId, var processVersion) ->
        new InterpreterEffect.ChildStarted(new ActivationId(activation), step,
            stepName, new RunId(childRunId),
            new ProcessRef(processId, processVersion));
      case EffectView.ChildClosed(var activation, var childRunId, var cause) ->
        new InterpreterEffect.ChildClosed(new ActivationId(activation),
            new RunId(childRunId), byValue(Closing.Cause.values(),
                Closing.Cause::value, cause));
      case EffectView.ActivityStarted(var activation, var step, var stepName, var activityType, var activityTitle, var connectionName, var effectKey) ->
        new InterpreterEffect.ActivityStarted(new ActivationId(activation),
            step, stepName, activityType, activityTitle, connectionName,
            effectKey);
      case EffectView.ActivityCompleted(var activation, var summary) ->
        new InterpreterEffect.ActivityCompleted(new ActivationId(activation),
            summary);
      case EffectView.CompensationStarted(var activation, var compensationOf, var stepName, var form, var assignee) ->
        new InterpreterEffect.CompensationStarted(new ActivationId(activation),
            compensationOf, stepName, formOf(form), assigneeOf(assignee));
      case EffectView.CompensationCompleted(var activation, var compensationOf) ->
        new InterpreterEffect.CompensationCompleted(
            new ActivationId(activation), compensationOf);
      case EffectView.SignalSubscriptions(var subscriptions) ->
        new InterpreterEffect.SignalListeners(
            subscriptions.stream().map(SignalListener::of).toList());
      case EffectView.SignalListeners(var listeners) ->
        new InterpreterEffect.SignalListeners(listenersOf(listeners));
      case EffectView.SignalThrown(var step, var stepName, var signalName, var values) ->
        new InterpreterEffect.SignalThrown(step, stepName, signalName, values);
      case EffectView.SignalCaught(var step, var stepName, var exception, var exceptionName, var signalName, var interrupting) ->
        new InterpreterEffect.SignalCaught(step, stepName, exception,
            exceptionName, signalName, interrupting);
      case EffectView.MessageView about -> MessageTranslation.effectOf(about);
      case EffectView.RepetitionView about ->
        RepetitionTranslation.effectOf(about);
      case EffectView.BoundaryView about -> BoundaryTranslation.effectOf(about);
      case EffectView.EndView about -> EndTranslation.effectOf(about);
      case EffectView.RouteView about -> RouteTranslation.effectOf(about);
    };
  }

  private static InterpreterEffect errorOf(EffectView.ErrorView view) {
    return switch (view) {
      case EffectView.ErrorThrown(var step, var stepName, var errorCode, var errorName, var origin) ->
        new InterpreterEffect.ErrorThrown(step, stepName,
            Optional.ofNullable(errorCode), errorName,
            byValue(InterpreterEffect.ErrorOrigin.values(),
                InterpreterEffect.ErrorOrigin::value, origin));
      case EffectView.ErrorCaught(var step, var stepName, var exception, var exceptionName, var errorCode, var anyCode) ->
        new InterpreterEffect.ErrorCaught(step, stepName, exception,
            exceptionName, Optional.ofNullable(errorCode), anyCode);
      case EffectView.ErrorPropagated(var errorCode, var errorName) ->
        new InterpreterEffect.ErrorPropagated(
            Optional.ofNullable(errorCode), errorName);
    };
  }

  private static InterpreterEffect escalationOf(
      EffectView.EscalationView view) {
    return switch (view) {
      case EffectView.EscalationThrown(var step, var stepName, var escalationCode, var escalationName, var origin) ->
        new InterpreterEffect.EscalationThrown(step, stepName,
            Optional.ofNullable(escalationCode), escalationName,
            byValue(InterpreterEffect.EscalationOrigin.values(),
                InterpreterEffect.EscalationOrigin::value, origin));
      case EffectView.EscalationCaught(var step, var stepName, var exception, var exceptionName, var escalationCode, var interrupting, var anyCode) ->
        new InterpreterEffect.EscalationCaught(step, stepName, exception,
            exceptionName, Optional.ofNullable(escalationCode), interrupting,
            anyCode);
      case EffectView.EscalationUnresolved(var step, var stepName, var escalationCode, var escalationName, var origin) ->
        new InterpreterEffect.EscalationUnresolved(step, stepName,
            Optional.ofNullable(escalationCode), escalationName,
            byValue(InterpreterEffect.EscalationOrigin.values(),
                InterpreterEffect.EscalationOrigin::value, origin));
      case EffectView.EscalationPropagated(var escalationCode, var escalationName) ->
        new InterpreterEffect.EscalationPropagated(
            Optional.ofNullable(escalationCode), escalationName);
    };
  }

  private static TimerFiring firingOf(EffectView.FiringView view) {
    return new TimerFiring(Instant.parse(view.dueAt()),
        Instant.parse(view.armedAt()), Instant.parse(view.firedAt()));
  }

  private static Incident.Detail detailOf(EffectView.DetailView view) {
    return new Incident.Detail(Optional.ofNullable(view.code()),
        view.message());
  }

  private static Optional<TaskAssignee> assigneeOf(AssigneeView view) {
    if (view == null) {
      return Optional.empty();
    }
    return Optional.of(new TaskAssignee(byValue(TaskAssignee.Kind.values(),
        TaskAssignee.Kind::value, view.kind()), view.id()));
  }

  private static CandidateGap gapOf(EffectView.CandidateGapView view) {
    return new CandidateGap(view.position(),
        TaskCandidate.Kind.of(view.kind()), byValue(
            CandidateGap.Reason.values(), CandidateGap.Reason::value,
            view.reason()));
  }

  private static TaskCandidates candidatesOf(List<AssigneeView> views) {
    return new TaskCandidates(views.stream()
        .map(view -> new TaskCandidate(byValue(TaskCandidate.Kind.values(),
            TaskCandidate.Kind::value, view.kind()), view.id()))
        .toList());
  }

  private static TaskForm formOf(FormView form) {
    List<TaskForm.Option> choices = optionsOf(form.choices());
    List<TaskForm.ExceptionOption> exceptions = exceptionsOf(
        form.exceptions());
    return new TaskForm(
        byValue(TaskForm.StepKind.values(), TaskForm.StepKind::value,
            form.kind()),
        byValue(TaskForm.Resolution.values(), TaskForm.Resolution::value,
            form.resolution()),
        choices, exceptions, fieldsOf(form.fields()), form.initialValues(),
        Optional.ofNullable(form.item())
            .map(item -> new TaskForm.Item(item.index(), item.value())),
        Optional.ofNullable(form.description()),
        TaskBriefingTranslation.briefingOf(form.brief()),
        RepetitionTranslation.instanceOf(form.repetition()));
  }

  private static List<TaskForm.FormField> fieldsOf(List<FieldView> views) {
    List<TaskForm.FormField> fields = new ArrayList<>();
    for (FieldView field : views) {
      fields.add(new TaskForm.FormField(field.id(), field.label(),
          byValue(TaskForm.FieldType.values(), TaskForm.FieldType::value,
              field.type()),
          field.required(), field.options(), itemTypeOf(field),
          Optional.ofNullable(field.key()),
          Optional.ofNullable(field.visibleWhen()), fieldsOf(field.fields()),
          Optional.ofNullable(field.file())
              .map(file -> new FileRules(file.types(), file.maxBytes())),
          Optional.ofNullable(field.check())
              .map(check -> new FieldCheck(check.connectionId(), check.path(),
                  check.message(), check.whenUnavailable()))));
    }
    return fields;
  }

  private static Optional<TaskForm.ItemType> itemTypeOf(FieldView field) {
    if (field.itemType() == null) {
      return Optional.empty();
    }
    return Optional.of(byValue(TaskForm.ItemType.values(),
        TaskForm.ItemType::value, field.itemType()));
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
      exceptions.add(exceptionOf(view));
    }
    return exceptions;
  }

  private static TaskForm.ExceptionOption exceptionOf(ExceptionView view) {
    return new TaskForm.ExceptionOption(view.id(), view.name(),
        view.interrupting());
  }

  private static List<SignalListener> listenersOf(
      List<EffectView.SignalListenerView> views) {
    List<SignalListener> listeners = new ArrayList<>();
    for (EffectView.SignalListenerView view : views) {
      listeners.add(new SignalListener(
          new SignalSubscription(view.step(), view.activation(),
              view.signal()),
          view.stepName(), Optional.ofNullable(view.exception())
              .map(EffectTranslation::exceptionOf)));
    }
    return listeners;
  }

  static <E> E byValue(E[] values, Function<E, String> valueOf,
      String value) {
    for (E candidate : values) {
      if (valueOf.apply(candidate).equals(value)) {
        return candidate;
      }
    }
    throw new IllegalArgumentException("valor desconhecido: " + value);
  }
}
