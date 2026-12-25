package dev.processplatform.task.consumer.adapters.in.queue;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.task.core.application.service.ApplyDecisionRejection;
import dev.processplatform.task.core.application.service.BlockRunTasks;
import dev.processplatform.task.core.application.service.CloseRunTasks;
import dev.processplatform.task.core.application.service.CompleteDelegatedTask;
import dev.processplatform.task.core.application.service.OpenTask;
import dev.processplatform.task.core.application.service.ReleaseRunTasks;
import dev.processplatform.task.core.application.service.SupersedeMigratedTasks;
import dev.processplatform.task.core.application.service.WithdrawTask;
import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.RejectionReason;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WithdrawalReason;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Leva cada mensagem da fila de entrada ao caso de uso do núcleo pelo tipo
 * dela (ADR 0040); o tipo sem caso de uso é falha da mensagem.
 */
@ApplicationScoped
public class InboxMessages {

  static final String TASK_DISPATCHED = "task.dispatched.v1";
  static final String RUN_PAUSED = "run.paused.v1";
  static final String RUN_RESUMED = "run.resumed.v1";
  static final String DECISION_REJECTED = "run.decision-rejected.v1";
  static final String RUN_CLOSED = "run.closed.v1";
  static final String COMPLETION_REQUESTED = "task.completion-requested.v1";
  static final String TASK_WITHDRAWN = "task.withdrawn.v1";
  static final String RUN_MIGRATED = "run.migrated.v1";

  private final OpenTask openTask;
  private final BlockRunTasks blockRunTasks;
  private final ReleaseRunTasks releaseRunTasks;
  private final ApplyDecisionRejection applyDecisionRejection;
  private final CloseRunTasks closeRunTasks;
  private final CompleteDelegatedTask completeDelegatedTask;
  private final WithdrawTask withdrawTask;
  private final SupersedeMigratedTasks supersedeMigratedTasks;

  public InboxMessages(OpenTask openTask, BlockRunTasks blockRunTasks,
      ReleaseRunTasks releaseRunTasks,
      ApplyDecisionRejection applyDecisionRejection, RunEndings runEndings,
      CompleteDelegatedTask completeDelegatedTask,
      WithdrawTask withdrawTask) {
    Objects.requireNonNull(runEndings, "runEndings");
    this.supersedeMigratedTasks = runEndings.migrated();
    this.closeRunTasks = runEndings.close();
    this.openTask = Objects.requireNonNull(openTask, "openTask");
    this.blockRunTasks = Objects.requireNonNull(blockRunTasks,
        "blockRunTasks");
    this.releaseRunTasks = Objects.requireNonNull(releaseRunTasks,
        "releaseRunTasks");
    this.applyDecisionRejection = Objects
        .requireNonNull(applyDecisionRejection, "applyDecisionRejection");
    this.completeDelegatedTask = Objects.requireNonNull(completeDelegatedTask,
        "completeDelegatedTask");
    this.withdrawTask = Objects.requireNonNull(withdrawTask, "withdrawTask");
  }

  /**
   * Aplica a mensagem e emite o que ela deixou, para a linha do resultado: a
   * tarefa e o estado dela ou, na mensagem da execução inteira, quantas tarefas
   * ela alcançou.
   */
  public Uni<String> apply(InboxMessage message) {
    return switch (message.type()) {
      case TASK_DISPATCHED -> openTask
          .execute(new OpenTask.Command(Dispatches.of(message),
              message.context()))
          .map(InboxMessages::described);
      case RUN_PAUSED -> blockRunTasks
          .execute(new BlockRunTasks.Command(message.workspace(),
              runOf(message), message.aggregateVersion(), message.context()))
          .map(InboxMessages::counted);
      case RUN_RESUMED -> releaseRunTasks
          .execute(new ReleaseRunTasks.Command(message.workspace(),
              runOf(message), message.aggregateVersion(), message.context()))
          .map(InboxMessages::counted);
      case DECISION_REJECTED -> applyDecisionRejection
          .execute(new ApplyDecisionRejection.Command(message.workspace(),
              taskOf(message), reasonOf(message),
              refusalOf(message), message.context()))
          .map(InboxMessages::described);
      case RUN_CLOSED -> closeRunTasks
          .execute(new CloseRunTasks.Command(message.workspace(),
              runOf(message), message.aggregateVersion(), message.context()))
          .map(InboxMessages::counted);
      case COMPLETION_REQUESTED -> completeDelegatedTask
          .execute(new CompleteDelegatedTask.Command(message.workspace(),
              taskOf(message), runOf(message),
              message.text("cardTitle"), message.personContext()))
          .map(InboxMessages::described);
      case TASK_WITHDRAWN -> withdrawTask
          .execute(new WithdrawTask.Command(message.workspace(),
              taskOf(message), runOf(message),
              new ActivationId(message.text("activationId")),
              withdrawalOf(message), message.context()))
          .map(InboxMessages::described);
      case RUN_MIGRATED -> supersedeMigratedTasks
          .execute(new SupersedeMigratedTasks.Command(message.workspace(),
              runOf(message), new RunId(message.text("migratedTo")),
              new ActivationId(message.text("activationId")),
              message.aggregateVersion(), message.context()))
          .replaceWith("migratedTo=" + message.text("migratedTo"));
      default -> Uni.createFrom().failure(new IllegalArgumentException(
          "tipo de mensagem sem caso de uso no task: " + message.type()));
    };
  }

  /**
   * WHY: a tarefa que já não estava aberta fica como estava, e o estado diz
   * como a mensagem a encontrou.
   */
  private static String described(HumanTask task) {
    return "taskId=" + task.id().value() + " state=" + task.state().value();
  }

  private static String counted(List<HumanTask> tasks) {
    return "tasks=" + tasks.size();
  }

  private static TaskId taskOf(InboxMessage message) {
    return new TaskId(message.text("taskId"));
  }

  private static RunId runOf(InboxMessage message) {
    return new RunId(message.text("runId"));
  }

  private static RejectionReason reasonOf(InboxMessage message) {
    return MessageValues.named(RejectionReason.values(),
        RejectionReason::value, message.text("reason"));
  }

  /** O texto da recusa, opcional no esquema. */
  private static Optional<String> refusalOf(InboxMessage message) {
    JsonNode text = message.body().path("message");
    if (!text.isTextual() || text.asText().isBlank()) {
      return Optional.empty();
    }
    return Optional.of(text.asText());
  }

  private static WithdrawalReason withdrawalOf(InboxMessage message) {
    return MessageValues.named(WithdrawalReason.values(),
        WithdrawalReason::value, message.text("reason"));
  }
}
