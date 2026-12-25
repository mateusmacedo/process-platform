package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardDelegating;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMove;
import dev.processplatform.board.core.domain.model.ColumnGuard;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.DoneEntry;
import dev.processplatform.board.core.domain.model.ProcessTask;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunReservation;
import dev.processplatform.board.core.domain.model.WipAdmission;
import dev.processplatform.board.core.domain.model.WorkspaceGrants;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Move o cartão para outra coluna do quadro ou para outro lugar da mesma
 * coluna: logo antes de um cartão da coluna de destino ou, sem ele, no fim
 * dela. O cartão que já está no lugar pedido fica como está, sem gravação. Na
 * entrada da coluna de conclusão valem as barreiras ligadas no quadro
 * ({@link DoneEntry}), e o pai do cartão que muda de coluna é gravado junto,
 * com a contagem dos filhos por coluna ({@link CardMoving}). Na coluna de
 * gatilho de um vínculo, o cartão sem execução a reserva e grava o pedido de
 * início na mesma transação ({@link BoardBindings#startingOnEntry}). A coluna
 * protegida pelo vínculo recusa a pessoa com {@code card_guarded_column}
 * ({@link ColumnGuard}): durante a execução, pela versão fixada na reserva;
 * fora dela, pelos vínculos do tipo do cartão. O cartão filho que executa uma
 * etapa delegada e entra na coluna de conclusão consulta a tarefa no
 * {@code task}, com a credencial de quem pede: a etapa que ainda pede dados
 * recusa com {@code card_blocked}, a bloqueada pela pausa, com
 * {@code run_paused} ({@link DoneEntry#requireStepResolved}), e a aberta
 * grava, na mesma transação, o pedido de conclusão da tarefa
 * ({@link CardDelegating#requestCompletion}).
 *
 * <p>
 * NOTE: quando outro pedido muda o cartão, as colunas ou os vizinhos entre a
 * leitura e a gravação, a gravação não acontece, e o caso de uso lê de novo e
 * tenta outra vez ({@link WriteAttempts}). A revisão que quem pede mandou e não
 * bate com a lida responde {@code precondition_failed}, sem nova tentativa.
 */
public final class MoveCard {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  private static final String BUSY = "O cartão ou as colunas receberam outras"
      + " mudanças ao mesmo tempo. Tente mover o cartão de novo.";

  /** NOTE: {@code before} ausente é o fim da coluna de destino. */
  public record Command(WorkspaceId workspace, CardId card, ColumnId target,
      Optional<CardId> before, Optional<Revision> expected,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(before, "before");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;
  private final Bindings bindings;
  private final Tasks tasks;
  private final Supplier<RunId> runs;
  private final CardMoving moving;

  public MoveCard(Grants grants, Boards boards, Columns columns, Cards cards,
      RunStarts starts, Tasks tasks, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    Objects.requireNonNull(starts, "starts");
    this.bindings = starts.bindings();
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.runs = starts.runs();
    this.moving = new CardMoving(columns, cards, clock);
  }

  public Uni<CardView> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .flatMap(granted -> moved(command, granted));
  }

  private Uni<CardView> moved(Command command, WorkspaceGrants granted) {
    CommandContext context = command.request()
        .by(Actor.of(granted.person()));
    return WriteAttempts.retrying(cards,
        WriteSubject.ofCard(command.workspace(), command.card())
            .within(context),
        () -> attempt(command, granted, context), BUSY);
  }

  private Uni<CardView> attempt(Command command, WorkspaceGrants granted,
      CommandContext context) {
    WorkspaceId workspace = command.workspace();
    ColumnId target = command.target();
    return CardLookup.requireLive(cards, workspace, command.card())
        .invoke(card -> requireExpected(card, command.expected()))
        .flatMap(card -> BoardLookup.require(boards, workspace, card.board())
            .flatMap(board -> delegatedTaskOf(workspace, board, card, target)
                .flatMap(task -> rulesFor(workspace, board, card, target)
                    .flatMap(rules -> moving.move(
                        new CardMoving.Request(workspace, board, card, target,
                            command.before(), WipAdmission.WITHIN_LIMIT,
                            task),
                        context,
                        (move, by) -> CardDelegating.requestCompletion(
                            rules.applied(card, move, board, runs.get(),
                                context, by),
                            task, granted, by))))));
  }

  /**
   * A tarefa da etapa que o cartão executa, consultada no {@code task} só
   * quando o cartão filho entra na coluna de conclusão; a tarefa que não
   * existe mais deixa o cartão livre.
   */
  private Uni<Optional<ProcessTask>> delegatedTaskOf(WorkspaceId workspace,
      Board board, Card card, ColumnId target) {
    if (card.delegation().isEmpty()
        || !DoneEntry.enters(board, card, target)) {
      return Uni.createFrom().item(Optional.empty());
    }
    return tasks.find(workspace, card.delegation().get().task())
        .map(Optional::ofNullable);
  }

  /**
   * WHY: o cartão que fica na coluna nunca inicia execução nem passa pela
   * guarda; o que já tem execução só lê a versão do vínculo fixada na
   * reserva; os demais leem os vínculos em uso do quadro.
   */
  private Uni<EntryRules> rulesFor(WorkspaceId workspace, Board board,
      Card card, ColumnId target) {
    if (card.isIn(target)) {
      return Uni.createFrom().item(EntryRules.FREE);
    }
    if (card.run().isPresent()) {
      RunReservation reservation = card.run().get();
      return bindings
          .version(workspace, board.id(), reservation.binding(),
              reservation.bindingVersion())
          .map(pinned -> new EntryRules(
              ColumnGuard.duringRun(Optional.ofNullable(pinned)),
              BoardBindings.none()));
    }
    return bindings.current(workspace, board.id()).map(BoardBindings::new)
        .map(found -> new EntryRules(ColumnGuard.outsideRun(found), found));
  }

  private static void requireExpected(Card card, Optional<Revision> expected) {
    if (expected.isPresent()) {
      card.revision().requireMatches(expected.get(), "O cartão");
    }
  }

  /** A guarda das colunas protegidas e os vínculos que podem iniciar. */
  private record EntryRules(ColumnGuard guard, BoardBindings bindings) {

    static final EntryRules FREE = new EntryRules(ColumnGuard.none(),
        BoardBindings.none());

    CardMove applied(Card read, CardMove move, Board board, RunId run,
        CommandContext context, Authorship by) {
      guard.requireEntry(read, move);
      return bindings.startingOnEntry(read, move, board, run, context, by);
    }
  }
}
