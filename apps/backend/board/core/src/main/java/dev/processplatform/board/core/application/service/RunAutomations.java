package dev.processplatform.board.core.application.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationEntry;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ChainGuard;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import io.smallrye.mutiny.Uni;

/**
 * Roda as automações ligadas do quadro cujo gatilho bate com um evento (ADR
 * 0047). Para cada automação, nesta ordem: a execução já gravada para o evento
 * (a entrega repetida não faz nada); a guarda de laço, antes da condição; a
 * condição em CEL; e as ações, em ordem.
 *
 * <p>
 * NOTE: a condição enxerga {@code entrada.evento} ({@code tipo} e
 * {@code versao} do evento) e {@code entrada.cartao} ({@code id},
 * {@code titulo} e {@code coluna} do cartão do evento, quando há um). Falha de
 * condição ou de ação é resultado do registro, nunca exceção: só a falha de
 * infraestrutura sobe, e o stream entrega o registro de novo.
 */
public final class RunAutomations {

  /** O tipo do evento sintético de uma agenda (ADR 0047). */
  static final String SCHEDULE_TYPE = "schedule";
  static final int SCHEDULE_VERSION = 1;

  /**
   * O evento que aciona: o fato, a corrente dele, o cartão quando há e a causa
   * do fechamento do processo, só no {@code run.closed}.
   */
  public record Trigger(String eventId, String type, int version,
      String correlationId, int depth, Optional<String> automationId,
      Optional<CardId> card, Optional<String> cause) {

    public Trigger {
      Objects.requireNonNull(eventId, "eventId");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(correlationId, "correlationId");
      Objects.requireNonNull(automationId, "automationId");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(cause, "cause");
    }

    public Trigger(String eventId, String type, int version,
        String correlationId, int depth, Optional<String> automationId,
        Optional<CardId> card) {
      this(eventId, type, version, correlationId, depth, automationId, card,
          Optional.empty());
    }
  }

  /**
   * O quadro é o informado, ou, quando não vem, o do cartão do gatilho; sem um
   * nem outro, nada roda.
   */
  public record Command(WorkspaceId workspace, Optional<BoardId> board,
      Trigger trigger) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(trigger, "trigger");
    }
  }

  private final Boards boards;
  private final Cards cards;
  private final Automations automations;
  private final AutomationExecutions executions;
  private final ExpressionEngine engine;
  private final AutomationActions actions;
  private final Clock clock;
  private final DeletedWorkspaces deletedWorkspaces;

  public RunAutomations(AutomationBoardPorts board, Cards cards,
      AutomationRulePorts rules, AutomationExecutions executions, Clock clock) {
    this(board, cards, rules, executions, clock,
        DeletedWorkspaces.none());
  }

  public RunAutomations(AutomationBoardPorts board, Cards cards,
      AutomationRulePorts rules, AutomationExecutions executions, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
    this.boards = Objects.requireNonNull(board.boards(), "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.automations = Objects.requireNonNull(rules.automations(),
        "automations");
    this.executions = Objects.requireNonNull(executions, "executions");
    this.engine = Objects.requireNonNull(rules.engine(), "engine");
    this.clock = Objects.requireNonNull(clock, "clock");
    CardPolicy policy = CardPolicy.forSystem(boards, cards, clock);
    this.actions = new AutomationActions(cards, board.cardTypes(),
        rules.validator(), policy,
        new CardMoving(board.columns(), cards, clock),
        board.bindings(), clock);
  }

  /**
   * O cartão que a tarefa delegou, para o gatilho {@code task.decided.v1}: a
   * decisão de uma tarefa chega sem o cartão, e o board o acha pela delegação
   * que ele mesmo guarda. Vazio quando nenhum cartão a tem.
   */
  public Uni<Optional<CardId>> delegatedCard(WorkspaceId workspace,
      dev.processplatform.board.core.domain.model.TaskId task) {
    return cards.delegatedTo(workspace, task).map(Optional::ofNullable);
  }

  /** As execuções gravadas agora; as que já existiam não entram na lista. */
  public Uni<List<AutomationExecution>> execute(Command command) {
    return execute(command, new Refusal());
  }

  /** O mesmo, anotando em {@code refusal} a recusa do workspace excluído. */
  public Uni<List<AutomationExecution>> execute(Command command,
      Refusal refusal) {
    return deletedWorkspaces.marked(command.workspace())
        .flatMap(closed -> {
          if (closed.booleanValue()) {
            refusal.refused = true;
            return Uni.createFrom().item(List.<AutomationExecution>of());
          }
          return run(command);
        });
  }

  /** Se o gatilho foi recusado porque o workspace foi excluído. */
  public static final class Refusal {

    private boolean refused;

    public boolean refused() {
      return refused;
    }
  }

  private Uni<List<AutomationExecution>> run(Command command) {
    WorkspaceId workspace = command.workspace();
    return eventCard(command).flatMap(eventCard -> {
      Optional<BoardId> boardId = command.board()
          .or(() -> eventCard.map(Card::board));
      if (boardId.isEmpty()) {
        return Uni.createFrom().item(List.<AutomationExecution>of());
      }
      return boards.find(workspace, boardId.get()).flatMap(board -> {
        if (board == null) {
          return Uni.createFrom().item(List.<AutomationExecution>of());
        }
        return automations.of(workspace, board.id())
            .flatMap(all -> inOrder(matching(all, command.trigger()),
                automation -> runOne(command, board, eventCard, automation,
                    Optional.empty())))
            .map(
                results -> results.stream().flatMap(Optional::stream).toList());
      });
    });
  }

  private Uni<Optional<Card>> eventCard(Command command) {
    if (command.trigger().card().isEmpty()) {
      return Uni.createFrom().item(Optional.empty());
    }
    return cards.find(command.workspace(), command.trigger().card().get())
        .map(Optional::ofNullable);
  }

  private static List<Automation> matching(List<Automation> all,
      Trigger trigger) {
    return all.stream()
        .filter(automation -> automation.definition().enabled())
        .filter(automation -> triggers(automation, trigger)).toList();
  }

  private static boolean triggers(Automation automation, Trigger trigger) {
    return automation.definition()
        .trigger() instanceof AutomationTrigger.Event(var type, var version)
        && type.equals(trigger.type())
        && version == trigger.version();
  }

  /**
   * Roda uma automação agendada num cartão da coluna de origem (ADR 0047). O
   * evento sintético é {@code automationId:instante:cardId}, com profundidade 0
   * e sem automação de origem, então o efeito sai com profundidade 1. Vazio
   * quando esse cartão já tem execução gravada para o instante.
   */
  public Uni<Optional<AutomationExecution>> runScheduled(WorkspaceId workspace,
      Board board, Automation automation, Card card, Instant scheduledAt) {
    String eventId = scheduledEventId(automation.id(), scheduledAt, card.id());
    Trigger trigger = new Trigger(eventId, SCHEDULE_TYPE, SCHEDULE_VERSION,
        eventId, 0, Optional.empty(), Optional.of(card.id()));
    return runOne(new Command(workspace, Optional.of(board.id()), trigger),
        board, Optional.of(card), automation, Optional.of(scheduledAt));
  }

  /** A chave do recibo de uma agenda: a mesma entrega acha a mesma execução. */
  static String scheduledEventId(AutomationId automation, Instant scheduledAt,
      CardId card) {
    return automation.value() + ":" + scheduledAt + ":" + card.value();
  }

  private Uni<Optional<AutomationExecution>> runOne(Command command,
      Board board, Optional<Card> eventCard, Automation automation,
      Optional<Instant> scheduledAt) {
    Trigger trigger = command.trigger();
    return executions.find(command.workspace(), board.id(), automation.id(),
        trigger.eventId()).flatMap(existing -> {
          if (existing != null) {
            return Uni.createFrom().item(Optional.<AutomationExecution>empty());
          }
          return decide(command, board, eventCard, automation, scheduledAt)
              .flatMap(
                  execution -> recordExecution(command, board.id(), automation,
                      execution))
              .map(Optional::of);
        });
  }

  /** A guarda de laço vem antes de avaliar a condição (ADR 0047, P37). */
  private Uni<AutomationExecution> decide(Command command, Board board,
      Optional<Card> eventCard, Automation automation,
      Optional<Instant> scheduledAt) {
    Trigger trigger = command.trigger();
    ChainGuard.Verdict verdict = ChainGuard.check(automation.id(),
        trigger.depth(), trigger.automationId().orElse(null));
    return switch (verdict) {
      case SELF_TRIGGERED -> Uni.createFrom().item(skipped(automation, trigger,
          AutomationExecution.SELF_TRIGGERED));
      case CHAIN_LIMIT -> Uni.createFrom().item(skipped(automation, trigger,
          AutomationExecution.CHAIN_LIMIT));
      case RUN -> condition(command, board, eventCard, automation, scheduledAt);
    };
  }

  private Uni<AutomationExecution> condition(Command command, Board board,
      Optional<Card> eventCard, Automation automation,
      Optional<Instant> scheduledAt) {
    Trigger trigger = command.trigger();
    Optional<String> condition = automation.definition().condition();
    if (condition.isEmpty()) {
      return actionsOf(command, board, eventCard, automation);
    }
    return family(command.workspace(), board, eventCard)
        .flatMap(family -> Uni.createFrom()
            .item(() -> engine.evaluate(condition.get(),
                scope(trigger, eventCard, scheduledAt, family)))
            .flatMap(evaluation -> switch (evaluation) {
              case NotEvaluated(String message) -> Uni.createFrom()
                  .item(failed(automation, trigger, message));
              case Evaluated(Boolean matches) -> matches.booleanValue()
                  ? actionsOf(command, board, eventCard, automation)
                  : Uni.createFrom().item(skipped(automation, trigger,
                      AutomationExecution.CONDITION_FALSE));
              case Evaluated other -> Uni.createFrom()
                  .item(failed(automation, trigger,
                      "A condição não resulta em verdadeiro ou falso."));
            }));
  }

  /**
   * O pai do cartão do evento e a contagem dos filhos dele, lidos do próprio
   * pai: sem pai, o id é vazio e as contagens são zero.
   */
  private Uni<Family> family(WorkspaceId workspace, Board board,
      Optional<Card> eventCard) {
    Optional<CardId> parentId = eventCard.flatMap(Card::parent);
    if (parentId.isEmpty()) {
      return Uni.createFrom().item(Family.NONE);
    }
    return cards.find(workspace, parentId.get()).map(parent -> {
      if (parent == null) {
        return new Family(parentId.get().value(), 0, 0);
      }
      int total = parent.children().total();
      int concluded = board.doneColumn()
          .map(done -> parent.children().in(done)).orElse(0);
      return new Family(parentId.get().value(), total, concluded);
    });
  }

  /** Os filhos do pai do cartão do evento: o id do pai e as contagens. */
  private record Family(String parent, int total, int concluded) {

    static final Family NONE = new Family("", 0, 0);
  }

  private Uni<AutomationExecution> actionsOf(Command command, Board board,
      Optional<Card> eventCard, Automation automation) {
    Trigger trigger = command.trigger();
    List<Integer> positions = new ArrayList<>();
    for (int position = 0; position < automation.definition().actions()
        .size(); position++) {
      positions.add(position);
    }
    return inOrder(positions, position -> actions.run(
        automation.definition().actions().get(position), position,
        effect(command, board, eventCard, automation, position)))
        .map(results -> AutomationExecution.ran(automation.id(),
            trigger.eventId(), trigger.type(), trigger.depth(), clock.instant(),
            results));
  }

  private static AutomationActions.Effect effect(Command command, Board board,
      Optional<Card> eventCard, Automation automation, int position) {
    Trigger trigger = command.trigger();
    CommandRequest request = new CommandRequest(
        new IdempotencyKey(effectKey(automation.id(), trigger.eventId(),
            position)),
        "automation#" + automation.id().value() + "#" + trigger.eventId()
            + "#" + position,
        trigger.correlationId(),
        ChainLink.effectOf(trigger.depth(), automation.id(),
            automation.definition().name(), trigger.eventId()));
    return new AutomationActions.Effect(command.workspace(), board, eventCard,
        request);
  }

  private Uni<AutomationExecution> recordExecution(Command command,
      BoardId board,
      Automation automation, AutomationExecution execution) {
    Trigger trigger = command.trigger();
    CommandRequest request = new CommandRequest(
        new IdempotencyKey(executionKey(automation.id(), trigger.eventId())),
        "execution#" + automation.id().value() + "#" + trigger.eventId(),
        trigger.correlationId());
    return executions.recordExecution(command.workspace(), board, execution,
        request.by(Actor.system()));
  }

  private AutomationExecution skipped(Automation automation, Trigger trigger,
      String reason) {
    return AutomationExecution.skipped(automation.id(), trigger.eventId(),
        trigger.type(), trigger.depth(), clock.instant(), reason);
  }

  private AutomationExecution failed(Automation automation, Trigger trigger,
      String detail) {
    return AutomationExecution.failed(automation.id(), trigger.eventId(),
        trigger.type(), trigger.depth(), clock.instant(),
        AutomationExecution.CONDITION_FAILED, detail);
  }

  /** A chave de efeito: a mesma entrega do mesmo evento acha o recibo dela. */
  static String effectKey(AutomationId automation, String eventId,
      int position) {
    return boundedKey("auto:" + automation.value() + ":" + eventId + ":"
        + position);
  }

  static String executionKey(AutomationId automation, String eventId) {
    return boundedKey("auto-run:" + automation.value() + ":" + eventId);
  }

  /**
   * WHY: a chave de idempotência tem até 128 caracteres, e a de uma agenda leva
   * o id da automação duas vezes (no prefixo e no evento sintético). Chave que
   * passa do limite vira o digest SHA-256 dela: a unicidade é a mesma, e o
   * tamanho fica fixo. As chaves de eventos de integração não mudam.
   */
  static String boundedKey(String key) {
    if (key.length() <= IdempotencyKey.MAX_LENGTH) {
      return key;
    }
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256")
          .digest(key.getBytes(StandardCharsets.UTF_8));
      return "sha256-" + HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException absent) {
      throw new IllegalStateException("SHA-256 is required by every JVM",
          absent);
    }
  }

  /**
   * A entrada da condição, montada pelo mesmo código do teste a seco. Quando o
   * evento não traz cartão, a entrada leva os neutros de cada chave.
   */
  private static Scope scope(Trigger trigger, Optional<Card> eventCard,
      Optional<Instant> scheduledAt, Family family) {
    AutomationEntry.EntryCard card = eventCard
        .map(found -> AutomationEntry.EntryCard.of(found, family.parent(),
            family.total(), family.concluded()))
        .orElse(AutomationEntry.EntryCard.NONE);
    AutomationEntry.EntryEvent event = new AutomationEntry.EntryEvent(
        trigger.type(), trigger.version(), scheduledAt, trigger.cause());
    return new AutomationEntry(event, card).scope();
  }

  /** Aplica {@code step} aos itens um a um, na ordem, e junta os resultados. */
  static <T, R> Uni<List<R>> inOrder(List<T> items,
      Function<T, Uni<R>> step) {
    return inOrderFrom(items, 0, List.of(), step);
  }

  private static <T, R> Uni<List<R>> inOrderFrom(List<T> items, int index,
      List<R> done, Function<T, Uni<R>> step) {
    if (index == items.size()) {
      return Uni.createFrom().item(done);
    }
    return step.apply(items.get(index)).flatMap(result -> {
      List<R> next = new ArrayList<>(done);
      next.add(result);
      return inOrderFrom(items, index + 1, next, step);
    });
  }
}
