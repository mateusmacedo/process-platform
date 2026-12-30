package dev.processplatform.run.persistence;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.CandidateGap;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunFact.AboutActivity;
import dev.processplatform.run.core.domain.model.RunFact.AboutAdHocActivity;
import dev.processplatform.run.core.domain.model.RunFact.AboutBoundary;
import dev.processplatform.run.core.domain.model.RunFact.AboutChild;
import dev.processplatform.run.core.domain.model.RunFact.AboutIncident;
import dev.processplatform.run.core.domain.model.RunFact.AboutMessage;
import dev.processplatform.run.core.domain.model.RunFact.AboutMigration;
import dev.processplatform.run.core.domain.model.RunFact.AboutProcessEvent;
import dev.processplatform.run.core.domain.model.RunFact.AboutRepetition;
import dev.processplatform.run.core.domain.model.RunFact.AboutRoute;
import dev.processplatform.run.core.domain.model.RunFact.ActivityCompleted;
import dev.processplatform.run.core.domain.model.RunFact.ActivityStarted;
import dev.processplatform.run.core.domain.model.RunFact.ActivityWithdrawn;
import dev.processplatform.run.core.domain.model.RunFact.CancellationRequested;
import dev.processplatform.run.core.domain.model.RunFact.CandidatesUnresolved;
import dev.processplatform.run.core.domain.model.RunFact.ChildClosed;
import dev.processplatform.run.core.domain.model.RunFact.ChildStarted;
import dev.processplatform.run.core.domain.model.RunFact.ChildWithdrawn;
import dev.processplatform.run.core.domain.model.RunFact.CompensationCompleted;
import dev.processplatform.run.core.domain.model.RunFact.CompensationStarted;
import dev.processplatform.run.core.domain.model.RunFact.DecisionRejected;
import dev.processplatform.run.core.domain.model.RunFact.ErrorCaught;
import dev.processplatform.run.core.domain.model.RunFact.ErrorPropagated;
import dev.processplatform.run.core.domain.model.RunFact.ErrorThrown;
import dev.processplatform.run.core.domain.model.RunFact.EscalationCaught;
import dev.processplatform.run.core.domain.model.RunFact.EscalationPropagated;
import dev.processplatform.run.core.domain.model.RunFact.EscalationThrown;
import dev.processplatform.run.core.domain.model.RunFact.EscalationUnresolved;
import dev.processplatform.run.core.domain.model.RunFact.SignalCaught;
import dev.processplatform.run.core.domain.model.RunFact.SignalThrown;
import dev.processplatform.run.core.domain.model.RunFact.IncidentOpened;
import dev.processplatform.run.core.domain.model.RunFact.IncidentResolutionRejected;
import dev.processplatform.run.core.domain.model.RunFact.IncidentResolutionRequested;
import dev.processplatform.run.core.domain.model.RunFact.IncidentResolved;
import dev.processplatform.run.core.domain.model.RunFact.IncidentWithdrawn;
import dev.processplatform.run.core.domain.model.RunFact.MigrationAborted;
import dev.processplatform.run.core.domain.model.RunFact.MigrationRequested;
import dev.processplatform.run.core.domain.model.RunFact.MigrationSwapRequested;
import dev.processplatform.run.core.domain.model.RunFact.MilestoneRequested;
import dev.processplatform.run.core.domain.model.RunFact.MilestoneSettled;
import dev.processplatform.run.core.domain.model.RunFact.PauseRequested;
import dev.processplatform.run.core.domain.model.RunFact.ResumeRequested;
import dev.processplatform.run.core.domain.model.RunFact.RunClosed;
import dev.processplatform.run.core.domain.model.RunFact.RunMigrated;
import dev.processplatform.run.core.domain.model.RunFact.RunPaused;
import dev.processplatform.run.core.domain.model.RunFact.RunResumed;
import dev.processplatform.run.core.domain.model.RunFact.RunStarted;
import dev.processplatform.run.core.domain.model.RunFact.ScopeTerminated;
import dev.processplatform.run.core.domain.model.RunFact.SignalRejected;
import dev.processplatform.run.core.domain.model.RunFact.SignalRequested;
import dev.processplatform.run.core.domain.model.RunFact.SignalWaitStarted;
import dev.processplatform.run.core.domain.model.RunFact.SignalWaitWithdrawn;
import dev.processplatform.run.core.domain.model.RunFact.StepDecided;
import dev.processplatform.run.core.domain.model.RunFact.TaskDispatched;
import dev.processplatform.run.core.domain.model.RunFact.TaskWithdrawn;
import dev.processplatform.run.core.domain.model.RunFact.TimerStarted;
import dev.processplatform.run.core.domain.model.RunFact.TimerWithdrawn;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.core.domain.model.TaskForm;

/**
 * NOTE: o corpo do evento da outbox, no formato do esquema do tipo em
 * {@code packages/contracts} (ADR 0031 e ADR 0032), com o {@code runId} e sem
 * os opcionais vazios. Os fatos que ficam na execução, sem esquema, levam os
 * próprios campos e o {@code runId}.
 */
final class EventBodies {

  private static final String RUN = "runId";
  private static final String CARD = "cardId";
  private static final String BOARD = "boardId";
  private static final String TASK = "taskId";
  private static final String ACTIVATION = "activationId";
  private static final String PROCESS = "processId";
  private static final String PROCESS_VERSION = "processVersion";
  private static final String STEP = "step";
  private static final String STEP_NAME = "stepName";
  private static final String MILESTONE = "milestone";
  private static final String REASON = "reason";
  private static final String DUE_AT = "dueAt";
  private static final String EVENT_NAME = "eventName";
  private static final String SIGNAL = "signalId";
  private static final String INCIDENT = "incidentId";
  private static final String KIND = "kind";
  private static final String CHILD = "childRunId";
  private static final String COMPENSATION_OF = "compensationOf";
  private static final String CAUSE = "cause";
  private static final String ACTIVITY_TITLE = "activityTitle";
  private static final String MESSAGE = "message";
  private static final String MIGRATED_FROM = "migratedFrom";
  private static final String MIGRATED_TO = "migratedTo";
  private static final String ERROR_NAME = "errorName";
  private static final String ESCALATION_NAME = "escalationName";
  private static final String ORIGIN = "origin";
  private static final String SIGNAL_NAME = "signalName";
  private static final String EXCEPTION = "exception";
  private static final String EXCEPTION_NAME = "exceptionName";
  private static final String INTERRUPTING = "interrupting";
  private static final String ANY_CODE = "anyCode";

  private EventBodies() {
  }

  static String of(RunFact fact) {
    ObjectNode body = switch (fact) {
      case RunStarted started -> started(started);
      case TaskDispatched dispatched -> dispatched(dispatched);
      case CandidatesUnresolved unresolved -> gaps(unresolved);
      case TimerStarted started -> run(started)
          .put(ACTIVATION, started.activationId()).put(STEP, started.step())
          .put(STEP_NAME, started.stepName())
          .put(DUE_AT, started.dueAt().toString());
      case TimerWithdrawn withdrawn -> run(withdrawn)
          .put(ACTIVATION, withdrawn.activationId())
          .put(REASON, withdrawn.reason());
      case SignalWaitStarted started -> signalWait(started);
      case SignalWaitWithdrawn withdrawn -> run(withdrawn)
          .put(ACTIVATION, withdrawn.activationId())
          .put(REASON, withdrawn.reason());
      case SignalRequested requested -> run(requested)
          .put(ACTIVATION, requested.activationId())
          .put(EVENT_NAME, requested.eventName())
          .put(SIGNAL, requested.signalId());
      case SignalRejected rejected -> run(rejected)
          .put(ACTIVATION, rejected.activationId())
          .put(EVENT_NAME, rejected.eventName())
          .put(SIGNAL, rejected.signalId()).put(REASON, rejected.reason());
      case StepDecided decided -> decided(decided);
      case MilestoneRequested requested -> run(requested)
          .put(CARD, requested.cardId()).put(BOARD, requested.boardId())
          .put(MILESTONE, requested.milestone());
      case MilestoneSettled settled -> reason(run(settled)
          .put(ACTIVATION, settled.activationId())
          .put(MILESTONE, settled.milestone()).put("result", settled.result())
          .put("columnId", settled.columnId()), settled.reason());
      case CancellationRequested requested -> reason(run(requested),
          requested.reason());
      case PauseRequested requested -> reason(run(requested),
          requested.reason());
      case ResumeRequested requested -> reason(run(requested),
          requested.reason());
      case RunPaused paused -> run(paused);
      case RunResumed resumed -> run(resumed);
      case RunClosed closed -> closed(closed);
      case AboutMigration about -> migration(about);
      case DecisionRejected rejected -> rejected(rejected);
      case TaskWithdrawn withdrawn -> run(withdrawn)
          .put(TASK, withdrawn.taskId())
          .put(ACTIVATION, withdrawn.activationId())
          .put(REASON, withdrawn.reason());
      case AboutIncident about -> incident(about);
      case AboutAdHocActivity about -> AdHocBodies.fill(run(about), about);
      case AboutChild about -> child(about);
      case CompensationStarted started -> run(started)
          .put(ACTIVATION, started.activationId())
          .put(COMPENSATION_OF, started.compensationOf())
          .put(STEP_NAME, started.stepName());
      case CompensationCompleted completed -> run(completed)
          .put(ACTIVATION, completed.activationId())
          .put(COMPENSATION_OF, completed.compensationOf());
      case AboutActivity about -> activity(about);
      case AboutProcessEvent about -> processEvent(about);
      case AboutRepetition about -> RepetitionBodies.fill(run(about), about);
    };
    return JsonText.write(body);
  }

  private static ObjectNode child(AboutChild fact) {
    return switch (fact) {
      case ChildStarted started -> run(started)
          .put(ACTIVATION, started.activationId()).put(STEP, started.step())
          .put(STEP_NAME, started.stepName())
          .put(CHILD, started.childRunId())
          .put(PROCESS, started.processId())
          .put(PROCESS_VERSION, started.processVersion());
      case ChildClosed closed -> run(closed)
          .put(ACTIVATION, closed.activationId())
          .put(CHILD, closed.childRunId()).put(CAUSE, closed.cause());
      case ChildWithdrawn withdrawn -> run(withdrawn)
          .put(ACTIVATION, withdrawn.activationId())
          .put(CHILD, withdrawn.childRunId())
          .put(REASON, withdrawn.reason());
    };
  }

  private static ObjectNode activity(AboutActivity fact) {
    return switch (fact) {
      case ActivityStarted started -> run(started)
          .put(ACTIVATION, started.activationId()).put(STEP, started.step())
          .put(STEP_NAME, started.stepName())
          .put("activityType", started.activityType())
          .put(ACTIVITY_TITLE, started.activityTitle())
          .put("connectionName", started.connectionName())
          .put("effectKey", started.effectKey());
      case ActivityCompleted completed -> run(completed)
          .put(ACTIVATION, completed.activationId())
          .put(STEP, completed.step()).put(STEP_NAME, completed.stepName())
          .put(ACTIVITY_TITLE, completed.activityTitle())
          .put("summary", completed.summary());
      case ActivityWithdrawn withdrawn -> run(withdrawn)
          .put(ACTIVATION, withdrawn.activationId())
          .put(REASON, withdrawn.reason());
    };
  }

  private static ObjectNode processEvent(AboutProcessEvent fact) {
    return switch (fact) {
      case ErrorThrown thrown -> thrownError(thrown);
      case ErrorCaught caught -> caughtError(caught);
      case ErrorPropagated propagated -> errorIdentity(run(propagated),
          propagated.errorCode()).put(ERROR_NAME, propagated.errorName());
      case EscalationThrown thrown -> thrownEscalation(thrown);
      case EscalationCaught caught -> caughtEscalation(caught);
      case EscalationUnresolved unresolved -> unresolvedEscalation(unresolved);
      case SignalThrown thrown -> thrownSignal(thrown);
      case SignalCaught caught -> caughtSignal(caught);
      case AboutMessage about -> MessageBodies.fill(run(about), about);
      case AboutBoundary about -> BoundaryBodies.fill(run(about), about);
      case AboutRoute about -> RouteBodies.fill(run(about), about);
      case ScopeTerminated terminated -> TerminationBodies
          .fill(run(terminated), terminated);
      case EscalationPropagated propagated -> escalationIdentity(
          run(propagated), propagated.escalationCode())
          .put(ESCALATION_NAME, propagated.escalationName());
    };
  }

  private static ObjectNode thrownError(ErrorThrown thrown) {
    ObjectNode body = run(thrown).put(STEP, thrown.step())
        .put(STEP_NAME, thrown.stepName());
    return errorIdentity(body, thrown.errorCode())
        .put(ERROR_NAME, thrown.errorName()).put(ORIGIN, thrown.origin());
  }

  private static ObjectNode caughtError(ErrorCaught caught) {
    ObjectNode body = run(caught).put(STEP, caught.step())
        .put(STEP_NAME, caught.stepName()).put(EXCEPTION, caught.exception())
        .put(EXCEPTION_NAME, caught.exceptionName())
        .put(ANY_CODE, caught.anyCode());
    return errorIdentity(body, caught.errorCode());
  }

  private static ObjectNode errorIdentity(ObjectNode body,
      Optional<String> errorCode) {
    errorCode.ifPresent(code -> body.put("errorCode", code));
    return body;
  }

  private static ObjectNode thrownSignal(SignalThrown thrown) {
    ObjectNode body = run(thrown).put(STEP, thrown.step())
        .put(STEP_NAME, thrown.stepName())
        .put(SIGNAL_NAME, thrown.signalName());
    body.set("values", JsonText.tree(thrown.values()));
    return body;
  }

  private static ObjectNode gaps(CandidatesUnresolved unresolved) {
    ObjectNode body = run(unresolved)
        .put(ACTIVATION, unresolved.activationId())
        .put(STEP, unresolved.step()).put(STEP_NAME, unresolved.stepName());
    ArrayNode gaps = body.putArray("gaps");
    for (CandidateGap gap : unresolved.gaps()) {
      gaps.addObject().put("position", gap.position())
          .put("kind", gap.kind().value())
          .put(REASON, gap.reason().value());
    }
    return body;
  }

  private static ObjectNode caughtSignal(SignalCaught caught) {
    return run(caught).put(STEP, caught.step())
        .put(STEP_NAME, caught.stepName()).put(EXCEPTION, caught.exception())
        .put(EXCEPTION_NAME, caught.exceptionName())
        .put(SIGNAL_NAME, caught.signalName())
        .put(INTERRUPTING, caught.interrupting());
  }

  private static ObjectNode thrownEscalation(EscalationThrown thrown) {
    ObjectNode body = run(thrown).put(STEP, thrown.step())
        .put(STEP_NAME, thrown.stepName());
    return escalationIdentity(body, thrown.escalationCode())
        .put(ESCALATION_NAME, thrown.escalationName())
        .put(ORIGIN, thrown.origin());
  }

  private static ObjectNode caughtEscalation(EscalationCaught caught) {
    ObjectNode body = run(caught).put(STEP, caught.step())
        .put(STEP_NAME, caught.stepName()).put(EXCEPTION, caught.exception())
        .put(EXCEPTION_NAME, caught.exceptionName())
        .put(INTERRUPTING, caught.interrupting())
        .put(ANY_CODE, caught.anyCode());
    return escalationIdentity(body, caught.escalationCode());
  }

  private static ObjectNode unresolvedEscalation(
      EscalationUnresolved unresolved) {
    ObjectNode body = run(unresolved).put(STEP, unresolved.step())
        .put(STEP_NAME, unresolved.stepName());
    return escalationIdentity(body, unresolved.escalationCode())
        .put(ESCALATION_NAME, unresolved.escalationName())
        .put(ORIGIN, unresolved.origin());
  }

  private static ObjectNode escalationIdentity(ObjectNode body,
      Optional<String> escalationCode) {
    escalationCode.ifPresent(code -> body.put("escalationCode", code));
    return body;
  }

  private static ObjectNode migration(AboutMigration fact) {
    return switch (fact) {
      case RunMigrated migrated -> migrated(migrated);
      case MigrationRequested requested -> run(requested);
      case MigrationAborted aborted -> run(aborted);
      case MigrationSwapRequested swap -> swapRequested(swap);
    };
  }

  private static ObjectNode incident(AboutIncident fact) {
    return switch (fact) {
      case IncidentOpened opened -> incidentOpened(opened);
      case IncidentResolutionRequested requested -> resolutionRequested(
          requested);
      case IncidentResolutionRejected rejected -> message(run(rejected)
          .put(INCIDENT, rejected.incidentId())
          .put(REASON, rejected.reason()), rejected.message());
      case IncidentResolved resolved -> run(resolved)
          .put(INCIDENT, resolved.incidentId())
          .put(ACTIVATION, resolved.activationId())
          .put(KIND, resolved.kind());
      case IncidentWithdrawn withdrawn -> run(withdrawn)
          .put(INCIDENT, withdrawn.incidentId())
          .put(ACTIVATION, withdrawn.activationId())
          .put(REASON, withdrawn.reason());
    };
  }

  /**
   * O corpo do pedido de troca da reserva, {@code card.run-swap-requested.v1}.
   */
  private static ObjectNode swapRequested(MigrationSwapRequested swap) {
    ObjectNode body = JsonText.object().put(CARD, swap.cardId())
        .put(BOARD, swap.boardId()).put("fromRunId", swap.fromRunId())
        .put("toRunId", swap.toRunId()).put(PROCESS, swap.processId())
        .put("toVersion", swap.toVersion())
        .put("migrationId", swap.migrationId());
    var keys = body.putArray("milestoneKeys");
    swap.milestoneKeys().forEach(keys::add);
    return body;
  }

  private static ObjectNode run(RunFact fact) {
    return JsonText.object().put(RUN, fact.occurrence().aggregateId());
  }

  private static ObjectNode signalWait(SignalWaitStarted started) {
    ObjectNode body = run(started).put(ACTIVATION, started.activationId())
        .put(STEP, started.step()).put(STEP_NAME, started.stepName());
    started.eventName().ifPresent(event -> body.put(EVENT_NAME, event));
    started.dueAt().ifPresent(due -> body.put(DUE_AT, due.toString()));
    return body;
  }

  private static ObjectNode incidentOpened(IncidentOpened opened) {
    ObjectNode body = run(opened).put(INCIDENT, opened.incidentId())
        .put(ACTIVATION, opened.activationId()).put(STEP, opened.step())
        .put(STEP_NAME, opened.stepName()).put(CAUSE, opened.cause());
    opened.milestone().ifPresent(key -> body.put(MILESTONE, key));
    opened.detail().ifPresent(detail -> {
      ObjectNode reason = body.putObject("detail");
      detail.code().ifPresent(code -> reason.put("code", code));
      reason.put(MESSAGE, detail.message());
    });
    return body;
  }

  /**
   * O pedido de resolução, que é também o comando ao worker: os valores vão
   * como chegaram (texto, número, marca, nulo ou lista), e o responsável da
   * reatribuição falta na de qualquer membro.
   */
  private static ObjectNode resolutionRequested(
      IncidentResolutionRequested requested) {
    ObjectNode body = run(requested).put(INCIDENT, requested.incidentId())
        .put(ACTIVATION, requested.activationId())
        .put(KIND, requested.kind());
    requested.exit().ifPresent(exit -> body.put("exit", exit));
    body.set("values", JsonText.tree(requested.values()));
    requested.assignee().ifPresent(assignee -> assignee(body, assignee));
    requested.note().ifPresent(note -> body.put("note", note));
    if (!requested.notChecked().isEmpty()) {
      body.set("notChecked", JsonText.tree(requested.notChecked()));
    }
    requested.override()
        .ifPresent(used -> body.set("override", JsonText.tree(used)));
    return body;
  }

  private static ObjectNode message(ObjectNode body, Optional<String> text) {
    text.ifPresent(found -> body.put(MESSAGE, found));
    return body;
  }

  private static ObjectNode started(RunStarted started) {
    ObjectNode body = run(started).put(CARD, started.cardId())
        .put(BOARD, started.boardId()).put(PROCESS, started.processId())
        .put(PROCESS_VERSION, started.processVersion())
        .put("bindingKey", started.bindingKey())
        .put("bindingVersion", started.bindingVersion())
        .put("trigger", started.trigger());
    started.migratedFrom().ifPresent(from -> body.put(MIGRATED_FROM, from));
    return body;
  }

  private static ObjectNode migrated(RunMigrated migrated) {
    return run(migrated).put(MIGRATED_TO, migrated.migratedTo())
        .put(PROCESS, migrated.processId())
        .put("fromVersion", migrated.fromVersion())
        .put("toVersion", migrated.toVersion())
        .put(CARD, migrated.cardId()).put(BOARD, migrated.boardId())
        .put(ACTIVATION, migrated.activationId())
        .put("requestedBy", migrated.requestedBy())
        .put("migrationId", migrated.migrationId());
  }

  private static ObjectNode dispatched(TaskDispatched dispatched) {
    TaskForm form = dispatched.form();
    ObjectNode body = run(dispatched).put(TASK, dispatched.taskId())
        .put(ACTIVATION, dispatched.activationId())
        .put(CARD, dispatched.cardId()).put(BOARD, dispatched.boardId())
        .put(PROCESS, dispatched.processId())
        .put(PROCESS_VERSION, dispatched.processVersion())
        .put(STEP, dispatched.step()).put(STEP_NAME, dispatched.stepName())
        .put("nodeKind", form.kind().value())
        .put("resolution", form.resolution().value());
    options(body.putArray("choices"), form.choices());
    exceptions(body.putArray("exceptions"), form.exceptions());
    fields(body.putArray("fields"), form.fields());
    initials(body.putObject("initialValues"), form.initialValues());
    form.item().ifPresent(item -> item(body.putObject("item"), item));
    form.description().ifPresent(text -> body.put("description", text));
    dispatched.assignee().ifPresent(assignee -> assignee(body, assignee));
    dispatched.candidates().ifPresent(
        candidates -> TaskCandidateBodies.write(body, candidates));
    dispatched.dueAt()
        .ifPresent(dueAt -> body.put(DUE_AT, dueAt.toString()));
    TaskBriefingBodies.write(body, form.briefing());
    RepetitionBodies.write(body, form.repetition());
    return body;
  }

  /** Os campos da etapa ou, no grupo, os subcampos dele (ADR 0041). */
  private static void fields(ArrayNode target,
      List<TaskForm.FormField> fields) {
    for (TaskForm.FormField field : fields) {
      ObjectNode entry = target.addObject().put("id", field.id())
          .put("label", field.label()).put("type", field.type().value())
          .put("required", field.required());
      if (field.type() == TaskForm.FieldType.CHOICE) {
        texts(entry.putArray("options"), field.options());
      }
      field.itemType()
          .ifPresent(itemType -> entry.put("itemType", itemType.value()));
      if (field.type() == TaskForm.FieldType.GROUP) {
        fields(entry.putArray("fields"), field.fields());
      }
      field.file().ifPresent(rules -> texts(
          entry.putObject("file").put("maxBytes", rules.maxBytes())
              .putArray("types"),
          rules.types()));
      field.check().ifPresent(check -> entry.putObject("check")
          .put("connectionId", check.connectionId()).put("path", check.path())
          .put(MESSAGE, check.message())
          .put("whenUnavailable", check.whenUnavailable()));
      field.key().ifPresent(key -> entry.put("key", key));
      field.visibleWhen().ifPresent(rule -> entry.put("visibleWhen", rule));
    }
  }

  /** O item do "para cada": a posição e o valor, texto ou número. */
  private static void item(ObjectNode target, TaskForm.Item item) {
    target.put("index", item.index());
    if (item.value() instanceof String text) {
      target.put("value", text);
    } else {
      target.put("value", ((Number) item.value()).doubleValue());
    }
  }

  private static void assignee(ObjectNode body, TaskAssignee assignee) {
    body.putObject("assignee").put("kind", assignee.kind().value())
        .put("id", assignee.id());
  }

  /** O valor inicial é texto, marca ou lista de textos ({@code TaskForm}). */
  private static void initials(ObjectNode target,
      Map<String, Object> initialValues) {
    for (Map.Entry<String, Object> entry : initialValues.entrySet()) {
      Object value = entry.getValue();
      switch (value) {
        case Boolean mark -> target.put(entry.getKey(), mark);
        case List<?> items -> {
          ArrayNode texts = target.putArray(entry.getKey());
          items.forEach(item -> texts.add((String) item));
        }
        case null, default -> target.put(entry.getKey(), (String) value);
      }
    }
  }

  private static void options(ArrayNode target, List<TaskForm.Option> options) {
    for (TaskForm.Option option : options) {
      target.addObject().put("id", option.id()).put("name", option.name());
    }
  }

  private static void exceptions(ArrayNode target,
      List<TaskForm.ExceptionOption> exceptions) {
    for (TaskForm.ExceptionOption exception : exceptions) {
      target.addObject().put("id", exception.id())
          .put("name", exception.name())
          .put(INTERRUPTING, exception.interrupting());
    }
  }

  private static ObjectNode decided(StepDecided decided) {
    ObjectNode body = run(decided);
    decided.activationId().ifPresent(id -> body.put(ACTIVATION, id));
    body.put(STEP, decided.step()).put(STEP_NAME, decided.stepName());
    texts(body.putArray("exits"), decided.exits());
    return body;
  }

  private static ObjectNode rejected(DecisionRejected rejected) {
    ObjectNode body = run(rejected).put(TASK, rejected.taskId())
        .put(REASON, rejected.reason());
    rejected.message().ifPresent(text -> body.put(MESSAGE, text));
    return body;
  }

  private static ObjectNode closed(RunClosed closed) {
    ObjectNode body = run(closed).put(CARD, closed.cardId())
        .put(BOARD, closed.boardId()).put(CAUSE, closed.cause());
    Optional<Outcome> outcome = closed.outcome();
    outcome.ifPresent(found -> body.putObject("outcome")
        .put("kind", found.kind().value()).put("label", found.label()));
    return TerminationBodies.causedBy(reason(body, closed.reason()),
        closed.termination());
  }

  private static ObjectNode reason(ObjectNode body, Optional<String> reason) {
    reason.ifPresent(text -> body.put(REASON, text));
    return body;
  }

  private static void texts(ArrayNode target, List<String> values) {
    for (String value : values) {
      target.add(value);
    }
  }
}
