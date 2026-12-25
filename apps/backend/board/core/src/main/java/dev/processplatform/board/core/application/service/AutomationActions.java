package dev.processplatform.board.core.application.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationAction.LabelSource;
import dev.processplatform.board.core.domain.model.AutomationAction.PersonSource;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionResult;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardAssignment;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFieldChanges;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.CardTyping;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunTrigger;
import dev.processplatform.board.core.domain.model.SetFieldLiteral;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WorkspaceMember;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;

/**
 * As ações de uma automação, uma por vez, como {@code system} (ADR 0047). Cada
 * ação grava com a própria chave de efeito e com a corrente da automação, e
 * a recusa de uma regra do quadro ou de um dado que sumiu vira resultado
 * {@code FAILED} com o motivo, e não exceção.
 *
 * <p>
 * NOTE: {@link AutomationAction.StartProcess} reserva a execução do cartão do
 * evento na mesma gravação do pedido de início; cartão já ocupado vira
 * {@code SKIPPED}, e vínculo que sumiu vira {@code FAILED} (ADR 0047).
 */
final class AutomationActions {

  private static final String NO_CARD = "O evento não tem o cartão da ação.";
  private static final String RUN_ACTIVE = "O cartão já tem uma execução em"
      + " curso: a automação não iniciou outra.";
  private static final String RUN_BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo. A automação tentou de novo e não iniciou o processo.";
  private static final String NO_PARENT = "O cartão não tem pai.";
  private static final String NO_DONE_COLUMN = "O quadro não tem coluna de"
      + " conclusão.";
  private static final String ALREADY_THERE = "O cartão já está assim.";
  private static final String ARCHIVED = "O cartão está arquivado: nada a mover.";
  private static final String NO_LABEL_ON_BOARD = "Nenhuma etiqueta do pai está"
      + " no quadro.";

  /**
   * O que uma ação precisa: o quadro, o cartão do evento e o pedido de efeito.
   */
  record Effect(WorkspaceId workspace, Board board, Optional<Card> eventCard,
      CommandRequest request) {
    Effect {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(eventCard, "eventCard");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Cards cards;
  private final CardTypes cardTypes;
  private final CardFieldsValidator validator;
  private final CardPolicy policy;
  private final CardMoving moving;
  private final Bindings bindings;
  private final Clock clock;

  AutomationActions(Cards cards, CardTypes cardTypes,
      CardFieldsValidator validator, CardPolicy policy, CardMoving moving,
      Bindings bindings, Clock clock) {
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.cardTypes = Objects.requireNonNull(cardTypes, "cardTypes");
    this.validator = Objects.requireNonNull(validator, "validator");
    this.policy = Objects.requireNonNull(policy, "policy");
    this.moving = Objects.requireNonNull(moving, "moving");
  }

  /** O desfecho de uma ação, com o tipo dela na posição em que está. */
  Uni<ActionResult> run(AutomationAction action, int position, Effect effect) {
    return perform(action, effect)
        .map(done -> new ActionResult(position, kindOf(action),
            done.outcome(), done.reason()))
        .onFailure(BoardError.class)
        .recoverWithItem(failure -> new ActionResult(position, kindOf(action),
            ActionOutcome.FAILED,
            Optional.of(failure.getMessage())));
  }

  private Uni<Done> perform(AutomationAction action, Effect effect) {
    return switch (action) {
      case AutomationAction.MoveCard move -> move(move, effect);
      case AutomationAction.AssignCard assign -> assign(assign, effect);
      case AutomationAction.SetField set -> setField(set, effect);
      case AutomationAction.AddLabel label -> addLabel(label, effect);
      case AutomationAction.StartProcess start -> startProcess(start, effect);
    };
  }

  /**
   * Reserva a execução do cartão do evento como {@code system} (ADR 0047). O
   * vínculo sai pelo mesmo {@code requireFor} do início manual; a reserva que
   * já existe para este efeito fica como está, e outra execução ativa vira
   * {@code SKIPPED}, sem nova tentativa.
   */
  private Uni<Done> startProcess(AutomationAction.StartProcess start,
      Effect effect) {
    if (effect.eventCard().isEmpty()) {
      return Uni.createFrom().item(Done.ignored(NO_CARD));
    }
    CardId card = effect.eventCard().get().id();
    CommandContext context = effect.request().by(Actor.system());
    return WriteAttempts.retrying(cards,
        WriteSubject.ofCard(effect.workspace(), card).within(context),
        () -> reserveRun(start, effect, card, context), RUN_BUSY);
  }

  private Uni<Done> reserveRun(AutomationAction.StartProcess start,
      Effect effect, CardId cardId, CommandContext context) {
    WorkspaceId workspace = effect.workspace();
    return CardLookup.requireLive(cards, workspace, cardId).flatMap(card -> {
      if (card.run().isPresent() && !card.run().get().madeBy(context)) {
        return Uni.createFrom().item(Done.skipped(RUN_ACTIVE));
      }
      return bindings.current(workspace, effect.board().id())
          .map(BoardBindings::new)
          .flatMap(found -> {
            CardRunning.Start running = new CardRunning.Start(
                runIdOf(context), found.requireFor(start.binding(), card),
                RunTrigger.AUTOMATION);
            Authorship by = new Authorship(workspace, context.actor(),
                clock.instant());
            Change<Card> change = CardRunning.reserve(card, running, context,
                by);
            if (change.isEmpty()) {
              return Uni.createFrom().item(Done.applied());
            }
            return WriteAttempts.stale(cards.save(workspace, change, context))
                .map(saved -> Done.applied());
          });
    });
  }

  /**
   * WHY: o id da execução sai da chave do efeito, então a repetição do mesmo
   * efeito acha a mesma reserva em vez de criar outra.
   */
  private static RunId runIdOf(CommandContext context) {
    byte[] key = context.idempotencyKey().value()
        .getBytes(StandardCharsets.UTF_8);
    return new RunId(UUID.nameUUIDFromBytes(key).toString());
  }

  private Uni<Done> move(AutomationAction.MoveCard move, Effect effect) {
    return subjectCard(move.subject(), effect).flatMap(card -> {
      if (card == null) {
        return Uni.createFrom().item(Done.ignored(NO_CARD));
      }
      if (card.isArchived()) {
        return Uni.createFrom().item(Done.ignored(ARCHIVED));
      }
      Optional<ColumnId> target = columnOf(move.column(), card, effect);
      if (target.isEmpty()) {
        return Uni.createFrom().item(Done.ignored(NO_DONE_COLUMN));
      }
      if (card.column().equals(target.get())) {
        return Uni.createFrom().item(Done.ignored(ALREADY_THERE));
      }
      CardMoving.Request request = new CardMoving.Request(effect.workspace(),
          effect.board(), card, target.get(), Optional.empty());
      CommandContext context = effect.request().by(Actor.system());
      return WriteAttempts.retrying(cards,
          WriteSubject.ofCard(effect.workspace(), card.id()).within(context),
          () -> moving.move(request, context), BUSY)
          .map(view -> Done.applied());
    });
  }

  /**
   * A atribuição do sistema: a pessoa fixa foi conferida ao salvar, e o
   * responsável vai sem consultar o {@code access} (ADR 0047).
   */
  private Uni<Done> assign(AutomationAction.AssignCard assign, Effect effect) {
    return subjectCard(assign.subject(), effect).flatMap(card -> {
      if (card == null) {
        return Uni.createFrom().item(Done.ignored(NO_CARD));
      }
      return personOf(assign.person(), effect).flatMap(person -> {
        if (person.isEmpty()) {
          return Uni.createFrom().item(Done.ignored(NO_PARENT));
        }
        if (card.assignee().equals(person)) {
          return Uni.createFrom().item(Done.ignored(
              "O cartão já tem este responsável."));
        }
        WorkspaceMember member = new WorkspaceMember(effect.workspace(),
            person.get(), null);
        return policy.systemApply(targetOf(card, effect),
            (read, board, by) -> CardAssignment.assignTo(read, member, by))
            .map(view -> Done.applied());
      });
    });
  }

  private Uni<Done> setField(AutomationAction.SetField set, Effect effect) {
    return subjectCard(set.subject(), effect).flatMap(card -> {
      if (card == null) {
        return Uni.createFrom().item(Done.ignored(NO_CARD));
      }
      return policy.systemPlanned(targetOf(card, effect),
          (read, board, by) -> fieldsOf(read, effect).map(fields -> {
            CardFieldChanges changes = new CardFieldChanges(
                Map.of(set.field(), literalFor(fields, set)), Set.of());
            CardFieldValues values = CardFieldsCheck.require(validator, fields,
                changes.applyTo(read.fields().restrictedTo(fields)));
            return CardTyping.fill(read, values, by);
          })).map(view -> Done.applied());
    });
  }

  /**
   * O literal como o tipo do campo o lê. Um campo que o tipo não tem segue como
   * texto, e a conferência do validador o recusa; um literal que não serve ao
   * campo vira a recusa do próprio campo.
   */
  private static Object literalFor(CardFields fields,
      AutomationAction.SetField set) {
    Optional<CardField> field = fields.find(set.field());
    if (field.isEmpty()) {
      return set.value();
    }
    return SetFieldLiteral.valueFor(field.get(), set.value()).orElseThrow(
        () -> BoardError.invalidCardFields(
            "O valor não serve ao campo do cartão.",
            List.of(new BoardError.FieldRefusal(set.field(),
                "O valor não serve ao tipo deste campo."))));
  }

  private Uni<Done> addLabel(AutomationAction.AddLabel label, Effect effect) {
    return subjectCard(label.subject(), effect).flatMap(card -> {
      if (card == null) {
        return Uni.createFrom().item(Done.ignored(NO_CARD));
      }
      return labelsOf(label.label(), effect).flatMap(labels -> {
        if (labels.isEmpty()) {
          return Uni.createFrom().item(Done.ignored(NO_PARENT));
        }
        List<LabelId> onBoard = label.label() instanceof LabelSource.Fixed
            ? labels
            : labelsInCatalog(labels, effect.board());
        if (onBoard.isEmpty()) {
          return Uni.createFrom().item(Done.ignored(NO_LABEL_ON_BOARD));
        }
        return policy.systemApply(targetOf(card, effect),
            (read, board, by) -> addAll(read, onBoard, board, by))
            .map(view -> Done.applied());
      });
    });
  }

  /**
   * WHY: a etiqueta do pai que saiu do quadro é deixada de fora, como a herança
   * antiga fazia (ADR 0047). Uma etiqueta fixa que sumiu continua recusada,
   * porque aí a pessoa escolheu aquela etiqueta.
   */
  private static List<LabelId> labelsInCatalog(List<LabelId> labels,
      Board board) {
    return labels.stream()
        .filter(label -> board.labels().find(label).isPresent())
        .toList();
  }

  private static Change<Card> addAll(Card read, java.util.List<LabelId> labels,
      Board board, dev.processplatform.board.core.domain.model.Authorship by) {
    Change<Card> change = Change.none(read);
    for (LabelId label : labels) {
      change = change.andThen(card -> card.addLabel(label, board.labels(), by));
    }
    return change;
  }

  private Uni<CardFields> fieldsOf(Card read, Effect effect) {
    if (read.type().isEmpty()) {
      return Uni.createFrom().item(CardFields.none());
    }
    return cardTypes.find(effect.workspace(), effect.board().id(),
        read.type().get()).map(
            type -> type == null
                ? CardFields.none()
                : type.fields());
  }

  /** O cartão que a ação altera: o do evento, ou o pai dele. */
  private Uni<Card> subjectCard(CardSubject subject, Effect effect) {
    Optional<Card> event = effect.eventCard();
    if (event.isEmpty()) {
      return Uni.createFrom().nullItem();
    }
    if (subject == CardSubject.EVENT_CARD) {
      return Uni.createFrom().item(event.get());
    }
    Optional<CardId> parent = event.get().parent();
    if (parent.isEmpty()) {
      return Uni.createFrom().nullItem();
    }
    return cards.find(effect.workspace(), parent.get());
  }

  private Optional<ColumnId> columnOf(ColumnTarget column, Card card,
      Effect effect) {
    return switch (column) {
      case ColumnTarget.Fixed(var fixedColumn) -> Optional.of(fixedColumn);
      case ColumnTarget.Done() -> effect.board().doneColumn();
      case ColumnTarget.EventCardColumn event -> Optional
          .of(effect.eventCard().orElse(card).column());
    };
  }

  private Uni<Optional<PersonId>> personOf(PersonSource source, Effect effect) {
    if (source instanceof PersonSource.Fixed(var person)) {
      return Uni.createFrom().item(Optional.of(person));
    }
    Optional<CardId> parent = effect.eventCard().flatMap(Card::parent);
    if (parent.isEmpty()) {
      return Uni.createFrom().item(Optional.empty());
    }
    return cards.find(effect.workspace(), parent.get())
        .map(card -> card == null ? Optional.empty() : card.assignee());
  }

  private Uni<java.util.List<LabelId>> labelsOf(LabelSource source,
      Effect effect) {
    if (source instanceof LabelSource.Fixed(var label)) {
      return Uni.createFrom().item(java.util.List.of(label));
    }
    Optional<CardId> parent = effect.eventCard().flatMap(Card::parent);
    if (parent.isEmpty()) {
      return Uni.createFrom().item(java.util.List.of());
    }
    return cards.find(effect.workspace(), parent.get())
        .map(card -> card == null ? java.util.List.of() : card.labels());
  }

  private static CardTarget targetOf(Card card, Effect effect) {
    return new CardTarget(effect.workspace(), card.id(), Optional.empty(),
        effect.request());
  }

  static String kindOf(AutomationAction action) {
    return switch (action) {
      case AutomationAction.MoveCard ignored -> "move_card";
      case AutomationAction.AssignCard ignored -> "assign_card";
      case AutomationAction.SetField ignored -> "set_field";
      case AutomationAction.AddLabel ignored -> "add_label";
      case AutomationAction.StartProcess ignored -> "start_process";
    };
  }

  private static final String BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo. Tente de novo.";

  /** O resultado de uma ação antes da posição, que a chamada acrescenta. */
  private record Done(ActionOutcome outcome, Optional<String> reason) {
    static Done applied() {
      return new Done(ActionOutcome.APPLIED, Optional.empty());
    }

    static Done skipped(String reason) {
      return new Done(ActionOutcome.SKIPPED, Optional.of(reason));
    }

    static Done ignored(String reason) {
      return new Done(ActionOutcome.IGNORED, Optional.of(reason));
    }
  }
}
