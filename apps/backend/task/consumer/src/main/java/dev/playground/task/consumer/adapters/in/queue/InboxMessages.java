package dev.playground.task.consumer.adapters.in.queue;

import dev.playground.task.core.application.service.ApplyDecisionRejection;
import dev.playground.task.core.application.service.BlockRunTasks;
import dev.playground.task.core.application.service.CloseRunTasks;
import dev.playground.task.core.application.service.CompleteDelegatedTask;
import dev.playground.task.core.application.service.OpenTask;
import dev.playground.task.core.application.service.ReleaseRunTasks;
import dev.playground.task.core.application.service.SupersedeMigratedTasks;
import dev.playground.task.core.application.service.WithdrawTask;
import dev.playground.task.core.domain.model.ActivationId;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.RejectionReason;
import dev.playground.task.core.domain.model.RunId;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.WithdrawalReason;
import com.fasterxml.jackson.databind.JsonNode;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Objects;
import java.util.Optional;
import org.jboss.logging.Logger;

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
  private static final Logger LOG = Logger.getLogger(InboxMessages.class);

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
      ApplyDecisionRejection applyDecisionRejection,
      CloseRunTasks closeRunTasks,
      CompleteDelegatedTask completeDelegatedTask,
      WithdrawTask withdrawTask,
      SupersedeMigratedTasks supersedeMigratedTasks) {
    this.supersedeMigratedTasks = Objects
        .requireNonNull(supersedeMigratedTasks, "supersedeMigratedTasks");
    this.openTask = Objects.requireNonNull(openTask, "openTask");
    this.blockRunTasks = Objects.requireNonNull(blockRunTasks,
        "blockRunTasks");
    this.releaseRunTasks = Objects.requireNonNull(releaseRunTasks,
        "releaseRunTasks");
    this.applyDecisionRejection = Objects
        .requireNonNull(applyDecisionRejection, "applyDecisionRejection");
    this.closeRunTasks = Objects.requireNonNull(closeRunTasks,
        "closeRunTasks");
    this.completeDelegatedTask = Objects.requireNonNull(completeDelegatedTask,
        "completeDelegatedTask");
    this.withdrawTask = Objects.requireNonNull(withdrawTask, "withdrawTask");
  }

  public Uni<Void> apply(InboxMessage message) {
    return switch (message.type()) {
      case TASK_DISPATCHED -> openTask
          .execute(new OpenTask.Command(Dispatches.of(message),
              message.context()))
          .replaceWithVoid();
      case RUN_PAUSED -> blockRunTasks
          .execute(new BlockRunTasks.Command(message.workspace(),
              runOf(message), message.aggregateVersion(), message.context()))
          .replaceWithVoid();
      case RUN_RESUMED -> releaseRunTasks
          .execute(new ReleaseRunTasks.Command(message.workspace(),
              runOf(message), message.aggregateVersion(), message.context()))
          .replaceWithVoid();
      case DECISION_REJECTED -> applyDecisionRejection
          .execute(new ApplyDecisionRejection.Command(message.workspace(),
              taskOf(message), reasonOf(message),
              refusalOf(message), message.context()))
          .replaceWithVoid();
      case RUN_CLOSED -> closeRunTasks
          .execute(new CloseRunTasks.Command(message.workspace(),
              runOf(message), message.aggregateVersion(), message.context()))
          .replaceWithVoid();
      case COMPLETION_REQUESTED -> completeDelegatedTask
          .execute(new CompleteDelegatedTask.Command(message.workspace(),
              taskOf(message), runOf(message),
              message.text("cardTitle"), message.personContext()))
          .invoke(InboxMessages::logCompletion).replaceWithVoid();
      case TASK_WITHDRAWN -> withdrawTask
          .execute(new WithdrawTask.Command(message.workspace(),
              taskOf(message), runOf(message),
              new ActivationId(message.text("activationId")),
              withdrawalOf(message), message.context()))
          .replaceWithVoid();
      case RUN_MIGRATED -> supersedeMigratedTasks
          .execute(new SupersedeMigratedTasks.Command(message.workspace(),
              runOf(message), new RunId(message.text("migratedTo")),
              new ActivationId(message.text("activationId")),
              message.aggregateVersion(), message.context()))
          .replaceWithVoid();
      default -> Uni.createFrom().failure(new IllegalArgumentException(
          "tipo de mensagem sem caso de uso no task: " + message.type()));
    };
  }

  /**
   * WHY: a tarefa que já não estava aberta fica como estava, e a linha diz o
   * estado em que o pedido do cartão filho a encontrou.
   */
  private static void logCompletion(HumanTask task) {
    LOG.infof("Completion requested by the child card handled taskId=%s"
        + " state=%s", task.id().value(), task.state().value());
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
