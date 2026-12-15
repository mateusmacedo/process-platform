package dev.playground.board.consumer.adapters.in.queue;

import dev.playground.board.core.application.service.ApplyMilestone;
import dev.playground.board.core.application.service.CloseCardRun;
import dev.playground.board.core.application.service.Delivery;
import dev.playground.board.core.application.service.FinishDelegatedCard;
import dev.playground.board.core.application.service.ReleaseDelegatedSteps;
import dev.playground.board.core.application.service.Handling;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.IdempotencyKey;
import dev.playground.board.core.domain.model.RunCause;
import dev.playground.board.core.domain.model.RunId;
import dev.playground.board.core.domain.model.TaskAction;
import dev.playground.board.core.domain.model.TaskId;
import dev.playground.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.Objects;

/**
 * As mensagens que a {@code board-inbox} recebe (ADR 0040), cada uma no caso
 * de uso dela: o pedido de marco, o encerramento da execução (que libera o
 * cartão dono e desfaz o elo dos filhos delegados dela) e a decisão de uma
 * tarefa, que leva para a conclusão o cartão filho de uma etapa delegada.
 * O corpo que falta um campo ou traz um valor fora do esquema falha, e o SQS
 * a leva para a DLQ depois das tentativas.
 */
@ApplicationScoped
public class InboxCommands implements Inbox {

  static final String MILESTONE_REQUESTED = "card.milestone-requested.v1";
  static final String RUN_CLOSED = "run.closed.v1";
  static final String TASK_DECIDED = "task.decided.v1";

  private final ApplyMilestone applyMilestone;
  private final CloseCardRun closeCardRun;
  private final ReleaseDelegatedSteps releaseDelegatedSteps;
  private final FinishDelegatedCard finishDelegatedCard;

  @Inject
  public InboxCommands(ApplyMilestone applyMilestone,
      CloseCardRun closeCardRun, ReleaseDelegatedSteps releaseDelegatedSteps,
      FinishDelegatedCard finishDelegatedCard) {
    this.applyMilestone = Objects.requireNonNull(applyMilestone,
        "applyMilestone");
    this.closeCardRun = Objects.requireNonNull(closeCardRun, "closeCardRun");
    this.releaseDelegatedSteps = Objects
        .requireNonNull(releaseDelegatedSteps, "releaseDelegatedSteps");
    this.finishDelegatedCard = Objects.requireNonNull(finishDelegatedCard,
        "finishDelegatedCard");
  }

  @Override
  public Uni<Handling> apply(InboxMessage message) {
    return switch (message.type()) {
      case MILESTONE_REQUESTED -> milestone(message);
      case RUN_CLOSED -> closed(message);
      case TASK_DECIDED -> decided(message);
      default -> Uni.createFrom().failure(new MalformedMessage(
          "o board não consome o tipo " + message.type()));
    };
  }

  private Uni<Handling> milestone(InboxMessage message) {
    return Uni.createFrom()
        .item(() -> new ApplyMilestone.Command(deliveryOf(message),
            new RunId(message.text("runId")),
            new CardId(message.text("cardId")),
            required(message, "milestone"), message.aggregateVersion()))
        .flatMap(applyMilestone::execute);
  }

  private Uni<Handling> closed(InboxMessage message) {
    return Uni.createFrom()
        .item(() -> new CloseCardRun.Command(deliveryOf(message),
            new RunId(message.text("runId")),
            new CardId(message.text("cardId")),
            RunCause.of(message.text("cause"))
                .orElseThrow(() -> new MalformedMessage(
                    "causa de encerramento desconhecida"))))
        .flatMap(close -> closeCardRun.execute(close)
            .flatMap(owner -> releaseDelegatedSteps
                .execute(new ReleaseDelegatedSteps.Command(close.delivery(),
                    close.run(), close.card(), close.cause()))
                .map(children -> both(owner, children))));
  }

  /**
   * O resultado do encerramento no cartão dono e nos filhos delegados, numa
   * linha de log: aplicado quando algum dos dois mudou.
   */
  private static Handling both(Handling owner, Handling children) {
    boolean applied = owner.kind() == Handling.Kind.APPLIED
        || children.kind() == Handling.Kind.APPLIED;
    Handling.Kind kind = applied ? Handling.Kind.APPLIED : owner.kind();
    return new Handling(kind,
        "owner: " + owner.detail() + "; children: " + children.detail());
  }

  private Uni<Handling> decided(InboxMessage message) {
    return Uni.createFrom()
        .item(() -> new FinishDelegatedCard.Command(deliveryOf(message),
            new TaskId(message.text("taskId")),
            TaskAction.of(message.text("action"))
                .orElseThrow(() -> new MalformedMessage(
                    "ação de decisão desconhecida")),
            message.flag("interrupting", true)))
        .flatMap(finishDelegatedCard::execute);
  }

  private static Delivery deliveryOf(InboxMessage message) {
    return new Delivery(new WorkspaceId(message.workspaceId()),
        new IdempotencyKey(message.eventId()), message.correlationId());
  }

  private static String required(InboxMessage message, String field) {
    String value = message.text(field);
    if (value.isBlank()) {
      throw new MalformedMessage("o corpo não tem " + field);
    }
    return value;
  }

  /** A mensagem que o board não consegue aplicar como veio. */
  static final class MalformedMessage extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    MalformedMessage(String reason) {
      super(reason);
    }
  }
}
