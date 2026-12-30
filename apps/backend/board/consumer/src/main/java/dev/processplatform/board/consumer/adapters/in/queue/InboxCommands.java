package dev.processplatform.board.consumer.adapters.in.queue;

import java.util.Objects;
import java.util.Optional;

import org.jboss.logging.Logger;

import dev.processplatform.board.consumer.adapters.in.WorkspaceRefusals;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.Delivery;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.application.service.ShutDownBoardWorkspace;
import dev.processplatform.board.core.application.service.SwapCardRun;
import dev.processplatform.board.core.application.service.WorkspaceStatusUnanswered;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.RunCause;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.TaskAction;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceClosure;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * As mensagens que a {@code board-inbox} recebe (ADR 0040), cada uma no caso
 * de uso dela: o pedido de marco, a criação de um cartão, por uma integração
 * ou pela ocorrência de um Início por evento ({@link CardCreations}), o
 * encerramento da execução (que libera o cartão dono e desfaz o elo dos filhos
 * delegados dela), a troca de versão da execução e a decisão de uma tarefa,
 * que leva para a conclusão o cartão filho de uma etapa delegada.
 * O corpo que falta um campo ou traz um valor fora do esquema falha, e o SQS
 * a leva para a DLQ depois das tentativas.
 */
@ApplicationScoped
public class InboxCommands implements Inbox {

  private static final Logger LOG = Logger.getLogger(InboxCommands.class);

  static final String MILESTONE_REQUESTED = "card.milestone-requested.v1";
  static final String CARD_CREATE_REQUESTED = "card.create-requested.v1";
  static final String CARD_START_REQUESTED = "card.start-requested.v1";
  static final String RUN_CLOSED = "run.closed.v1";
  static final String TASK_DECIDED = "task.decided.v1";
  static final String RUN_SWAP_REQUESTED = "card.run-swap-requested.v1";
  static final String WORKSPACE_DELETED = "workspace.deleted.v1";
  private static final String CARD_ID = "cardId";

  private final ApplyMilestone applyMilestone;
  private final CloseCardRun closeCardRun;
  private final ReleaseDelegatedSteps releaseDelegatedSteps;
  private final FinishDelegatedCard finishDelegatedCard;
  private final RunAutomations runAutomations;
  private final CardCreations cardCreations;
  private final SwapCardRun swapCardRun;
  private final ShutDownBoardWorkspace shutDown;

  /**
   * WHY: os testes de outras mensagens montam o comando sem a criação de
   * cartão, que fica nula; o construtor injetado recebe a dependência.
   */
  public InboxCommands(ApplyMilestone applyMilestone,
      CloseCardRun closeCardRun, ReleaseDelegatedSteps releaseDelegatedSteps,
      FinishDelegatedCard finishDelegatedCard, RunAutomations runAutomations) {
    this(applyMilestone, closeCardRun, releaseDelegatedSteps,
        finishDelegatedCard, runAutomations, null);
  }

  public InboxCommands(ApplyMilestone applyMilestone,
      CloseCardRun closeCardRun, ReleaseDelegatedSteps releaseDelegatedSteps,
      FinishDelegatedCard finishDelegatedCard, RunAutomations runAutomations,
      CardCreations cardCreations) {
    this(applyMilestone, closeCardRun, releaseDelegatedSteps,
        finishDelegatedCard, runAutomations, cardCreations, null);
  }

  public InboxCommands(ApplyMilestone applyMilestone,
      CloseCardRun closeCardRun, ReleaseDelegatedSteps releaseDelegatedSteps,
      FinishDelegatedCard finishDelegatedCard, RunAutomations runAutomations,
      CardCreations cardCreations, SwapCardRun swapCardRun) {
    this(applyMilestone, closeCardRun, releaseDelegatedSteps,
        finishDelegatedCard, runAutomations, cardCreations, swapCardRun, null);
  }

  @Inject
  public InboxCommands(ApplyMilestone applyMilestone,
      CloseCardRun closeCardRun, ReleaseDelegatedSteps releaseDelegatedSteps,
      FinishDelegatedCard finishDelegatedCard, RunAutomations runAutomations,
      CardCreations cardCreations, SwapCardRun swapCardRun,
      ShutDownBoardWorkspace shutDown) {
    this.shutDown = shutDown;
    this.cardCreations = cardCreations;
    this.swapCardRun = swapCardRun;
    this.runAutomations = Objects.requireNonNull(runAutomations,
        "runAutomations");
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
      case CARD_CREATE_REQUESTED -> cardCreations.fromIntegration(message)
          .invoke(handling -> cardRefused(message, handling))
          .onFailure(WorkspaceStatusUnanswered.class)
          .invoke(InboxCommands::cardUnanswered);
      case CARD_START_REQUESTED -> cardCreations.forEventStart(message)
          .invoke(handling -> cardRefused(message, handling))
          .onFailure(WorkspaceStatusUnanswered.class)
          .invoke(InboxCommands::cardUnanswered);
      case WORKSPACE_DELETED -> workspaceDeleted(message);
      case RUN_CLOSED -> closed(message);
      case TASK_DECIDED -> decided(message);
      case RUN_SWAP_REQUESTED -> swapRun(message);
      default -> Uni.createFrom().failure(new MalformedMessage(
          "o board não consome o tipo " + message.type()));
    };
  }

  private static void cardRefused(InboxMessage message, Handling handling) {
    if (Handling.WORKSPACE_DELETED.equals(handling.detail())) {
      WorkspaceRefusals.refused(WorkspaceRefusals.CARD, message.workspaceId());
    }
  }

  private static void cardUnanswered(Throwable failure) {
    WorkspaceRefusals.unanswered(WorkspaceRefusals.CARD,
        (WorkspaceStatusUnanswered) failure);
  }

  private Uni<Handling> workspaceDeleted(InboxMessage message) {
    return Uni.createFrom().item(() -> closureOf(message))
        .flatMap(closure -> shutDown.execute(closure))
        .invoke(report -> LOG.infof("Workspace closed workspaceId=%s"
            + " eventId=%s automations=%d", message.workspaceId(),
            message.eventId(), report.automations()))
        .map(report -> new Handling(Handling.Kind.APPLIED,
            "automações desligadas: " + report.automations()));
  }

  private static WorkspaceClosure closureOf(InboxMessage message) {
    String deletedBy = required(message, "deletedBy");
    if (!message.workspaceId().equals(required(message, "workspaceId"))) {
      throw new MalformedMessage("o corpo traz outro workspace");
    }
    return new WorkspaceClosure(new WorkspaceId(message.workspaceId()),
        new PersonId(deletedBy), message.eventId(),
        message.occurredAt().orElseThrow(
            () -> new MalformedMessage("o evento não traz occurredAt")));
  }

  private Uni<Handling> swapRun(InboxMessage message) {
    return Uni.createFrom()
        .item(() -> new SwapCardRun.Command(deliveryOf(message),
            new CardRunning.Swap(new CardId(required(message, CARD_ID)),
                new RunId(required(message, "fromRunId")),
                new RunId(required(message, "toRunId")),
                new ProcessVersionRef(required(message, "processId"),
                    version(message, "toVersion")),
                required(message, "migrationId")),
            message.texts("milestoneKeys")))
        .flatMap(swapCardRun::execute);
  }

  static int version(InboxMessage message, String field) {
    try {
      return Integer.parseInt(required(message, field));
    } catch (NumberFormatException failure) {
      throw new MalformedMessage("o corpo traz " + field + " fora do número");
    }
  }

  private Uni<Handling> milestone(InboxMessage message) {
    return Uni.createFrom()
        .item(() -> new ApplyMilestone.Command(deliveryOf(message),
            new RunId(message.text("runId")),
            new CardId(message.text(CARD_ID)),
            required(message, "milestone"), message.aggregateVersion()))
        .flatMap(applyMilestone::execute);
  }

  private Uni<Handling> closed(InboxMessage message) {
    return Uni.createFrom()
        .item(() -> new CloseCardRun.Command(deliveryOf(message),
            new RunId(message.text("runId")),
            new CardId(message.text(CARD_ID)),
            RunCause.of(message.text("cause"))
                .orElseThrow(() -> new MalformedMessage(
                    "causa de encerramento desconhecida"))))
        .flatMap(close -> closeCardRun.execute(close)
            .flatMap(owner -> releaseDelegatedSteps
                .execute(new ReleaseDelegatedSteps.Command(close.delivery(),
                    close.run(), close.card(), close.cause()))
                .map(children -> both(owner, children)))
            .flatMap(handled -> automated(message, RUN_CLOSED,
                Optional.of(close.card()), handled)));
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

  /**
   * A decisão leva o cartão da delegação que o board guarda para a tarefa, lido
   * antes de a etapa fechar, porque fechar a etapa desfaz a delegação.
   */
  private Uni<Handling> decided(InboxMessage message) {
    TaskId task = new TaskId(message.text("taskId"));
    return runAutomations.delegatedCard(
        new WorkspaceId(message.workspaceId()), task)
        .flatMap(card -> finished(message, task)
            .flatMap(handled -> automated(message, TASK_DECIDED, card,
                handled)));
  }

  private Uni<Handling> finished(InboxMessage message, TaskId task) {
    return Uni.createFrom()
        .item(() -> new FinishDelegatedCard.Command(deliveryOf(message), task,
            TaskAction.of(message.text("action"))
                .orElseThrow(() -> new MalformedMessage(
                    "ação de decisão desconhecida")),
            message.flag("interrupting", true)))
        .flatMap(finishDelegatedCard::execute);
  }

  /** Roda as automações do evento e devolve o desfecho do comando. */
  private Uni<Handling> automated(InboxMessage message, String type,
      Optional<CardId> card, Handling handled) {
    if (card.isEmpty()) {
      return Uni.createFrom().item(handled);
    }
    String name = type.substring(0, type.lastIndexOf(".v"));
    Optional<String> cause = RUN_CLOSED.equals(type)
        ? Optional.of(message.text("cause"))
        : Optional.empty();
    RunAutomations.Trigger trigger = new RunAutomations.Trigger(
        message.eventId(), name, 1, message.correlationId(),
        message.chainDepth(), message.automationId(), card, cause);
    WorkspaceId workspace = new WorkspaceId(message.workspaceId());
    RunAutomations.Refusal refusal = new RunAutomations.Refusal();
    return runAutomations.execute(
        new RunAutomations.Command(workspace, Optional.empty(), trigger),
        refusal)
        .invoke(() -> automationRefused(refusal, workspace))
        .replaceWith(handled);
  }

  private static void automationRefused(RunAutomations.Refusal refusal,
      WorkspaceId workspace) {
    if (refusal.refused()) {
      WorkspaceRefusals.refused(WorkspaceRefusals.AUTOMATION,
          workspace.value());
    }
  }

  static Delivery deliveryOf(InboxMessage message) {
    return new Delivery(new WorkspaceId(message.workspaceId()),
        new IdempotencyKey(message.eventId()), message.correlationId());
  }

  static String required(InboxMessage message, String field) {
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
