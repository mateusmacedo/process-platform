package dev.processplatform.task.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.CardId;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.Decided;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.Occurrence;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.ProcessRef;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunPause;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskClaim;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.ExceptionOption;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Option;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskState;
import dev.processplatform.task.core.domain.model.WorkspaceId;

/** Tarefas de uma aprovação de compra, em cada forma que o item guarda. */
final class TaskSamples {

  static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  static final RunId RUN = new RunId("r-1");
  static final TaskId TASK = new TaskId("r-1.token-1");
  static final TaskId OTHER_TASK = new TaskId("r-1.token-2");
  static final Actor ANA = Actor.of(new PersonId("p-ana"));
  static final Instant OPENED = Instant.parse("2026-12-10T09:30:00.5Z");
  static final Revision READ = new Revision(4);
  static final Revision STORED = new Revision(5);

  private TaskSamples() {
  }

  /**
   * A aprovação: escolhe entre aprovar e recusar, com campos, exceção e os
   * valores com que dois campos começam.
   */
  static TaskForm approvalForm() {
    return new TaskForm(StepKind.APPROVAL, Resolution.CHOOSE,
        List.of(new Option("x-ok", "Aprovar"), new Option("x-no", "Recusar")),
        List.of(new ExceptionOption("e-late", "Atrasou", true)),
        List.of(
            new FormField("f-note", "Parecer", FieldType.LONG_TEXT, true,
                List.of()),
            new FormField("f-kind", "", FieldType.CHOICE, false,
                List.of("Serviço", "Produto")),
            new FormField("f-amount", "Valor", FieldType.NUMBER, false,
                List.of())),
        Map.of("f-kind", "Produto", "f-amount", "1000"));
  }

  static HumanTask openTask() {
    return task(TASK, TaskState.OPEN, RunPause.unknown(), Optional.empty());
  }

  /**
   * Decidida por Ana, numa execução que estava pausada, com valores de cada
   * tipo e um recusado (nulo).
   */
  static HumanTask decidedTask() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("f-note", "De acordo.");
    values.put("f-amount", new BigDecimal("18500.50"));
    values.put("f-count", 3);
    values.put("f-confirmed", true);
    values.put("f-due", null);
    TaskDecision decision = new TaskDecision(TaskDecision.Action.CHOOSE,
        List.of("x-ok"), values, Optional.of("Conferido."), Optional.empty());
    Decided decided = new Decided(decision, ANA,
        Instant.parse("2026-12-10T11:00:00Z"));
    return task(TASK, TaskState.DECIDED, new RunPause(true, 7),
        Optional.of(decided));
  }

  static HumanTask otherTask() {
    return task(OTHER_TASK, TaskState.BLOCKED, new RunPause(true, 7),
        Optional.empty());
  }

  /** A mesma tarefa, com outra revisão. */
  static HumanTask revised(HumanTask task, Revision revision) {
    return new HumanTask(task.id(), task.workspace(), task.run(),
        task.activation(), task.card(), task.board(), task.process(),
        task.step(), task.stepName(), task.form(), task.state(),
        task.runPause(), task.decided(), task.openedAt(), revision,
        task.rejection(), task.candidates(), task.claim(), task.dueAt(),
        task.successor(), task.handedOver(), task.priority());
  }

  /**
   * A tarefa aberta do responsável dado, assumida por Ana e com prazo, aberta
   * alguns minutos depois da de sempre.
   */
  static HumanTask claimedTask(TaskId id, TaskAssignee assignee,
      int minutesAfter) {
    return claimedTask(id, TaskCandidates.of(assignee), minutesAfter);
  }

  /** A mesma tarefa, com vários candidatos. */
  static HumanTask claimedTask(TaskId id, TaskCandidates candidates,
      int minutesAfter) {
    HumanTask open = task(id, TaskState.OPEN, RunPause.unknown(),
        Optional.empty());
    return new HumanTask(open.id(), open.workspace(), open.run(),
        open.activation(), open.card(), open.board(), open.process(),
        open.step(), open.stepName(), open.form(), open.state(),
        open.runPause(), open.decided(),
        OPENED.plusSeconds(60L * minutesAfter), open.revision(),
        Optional.empty(), candidates,
        Optional.of(new TaskClaim(new PersonId("p-ana"),
            Instant.parse("2026-12-10T10:00:00Z"))),
        Optional.of(Instant.parse("2026-12-11T09:30:00Z")));
  }

  static CommandContext context(Actor actor, String key) {
    return new CommandContext(actor, new IdempotencyKey(key), "hash-" + key,
        "corr-1");
  }

  static Occurrence occurrence(String actor, String cause) {
    return new Occurrence(WORKSPACE.value(), TASK.value(), actor, cause,
        "2026-12-10T12:00:00Z");
  }

  private static HumanTask task(TaskId id, TaskState state, RunPause pause,
      Optional<Decided> decided) {
    String activation = id.value().substring(id.value().indexOf('.') + 1);
    return new HumanTask(id, WORKSPACE, RUN, new ActivationId(activation),
        new CardId("c-1"), new BoardId("b-1"), new ProcessRef("p-buy", 2),
        "approve", "Aprovar", approvalForm(), state, pause, decided, OPENED,
        READ);
  }
}
