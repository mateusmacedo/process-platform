package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WriteSubject;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import io.smallrye.mutiny.Uni;

/**
 * Admite as esperas por vaga da coluna que um fato do {@code board} abriu
 * (ADR 0042), lendo a fila antes de tudo: vazia, nada mais é lido. No fato do
 * cartão, o quadro vem do cartão lido, e a espera dele que já está na coluna
 * acaba admitida fora da vez ({@link CapacityAdmission#arrived}).
 *
 * <p>
 * NOTE: a admissão que encontra a coluna disputada depois das tentativas
 * falha com {@code conflict}, e quem a chamou decide; o reconciliador tenta de
 * novo a cada minuto.
 */
public final class AdmitCapacityWaits {

  private static final String BUSY = "O cartão recebeu outras mudanças ao"
      + " mesmo tempo.";

  /**
   * A coluna que pode ter vaga e o quadro dela, ou o cartão do fato que a
   * abriu, quando o fato não traz o quadro.
   */
  public record Command(WorkspaceId workspace, ColumnId column,
      Optional<BoardId> board, Optional<CardId> card) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(card, "card");
      if (board.isEmpty() == card.isEmpty()) {
        throw new IllegalArgumentException(
            "a admissão recebe o quadro ou o cartão, um só");
      }
    }

    public static Command inBoard(WorkspaceId workspace, BoardId board,
        ColumnId column) {
      return new Command(workspace, column, Optional.of(board),
          Optional.empty());
    }

    public static Command openedBy(WorkspaceId workspace, CardId card,
        ColumnId column) {
      return new Command(workspace, column, Optional.empty(),
          Optional.of(card));
    }
  }

  /** O quadro do cartão do fato e o que a espera dele já fez. */
  private record Opened(BoardId board, CapacityAdmission.Tally tally) {
  }

  private final Boards boards;
  private final Cards cards;
  private final CapacityWaits waits;
  private final CapacityAdmission admission;
  private final DeletedWorkspaces deletedWorkspaces;

  public AdmitCapacityWaits(Boards boards, Columns columns, Cards cards,
      CapacityWaits waits, Clock clock) {
    this(boards, columns, cards, waits, clock,
        DeletedWorkspaces.none());
  }

  public AdmitCapacityWaits(Boards boards, Columns columns, Cards cards,
      CapacityWaits waits, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
    this.waits = Objects.requireNonNull(waits, "waits");
    this.admission = new CapacityAdmission(columns, cards, waits, clock);
  }

  public Uni<Handling> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return deletedWorkspaces.marked(command.workspace())
        .flatMap(closed -> closed.booleanValue()
            ? Uni.createFrom()
                .item(Handling.refused(Handling.WORKSPACE_DELETED))
            : admitted(command));
  }

  private Uni<Handling> admitted(Command command) {
    WorkspaceId workspace = command.workspace();
    if (command.board().isPresent()) {
      return admittedIn(workspace, command.board().get(), command.column(),
          CapacityAdmission.Tally.none());
    }
    CardId card = command.card().orElseThrow();
    return WriteAttempts
        .<Opened>retrying(cards, WriteSubject.ofCard(workspace, card),
            () -> opened(workspace, card), BUSY)
        .flatMap(opened -> {
          if (opened == null) {
            return ignored("card not found");
          }
          return admittedIn(workspace, opened.board(), command.column(),
              opened.tally());
        });
  }

  private Uni<Opened> opened(WorkspaceId workspace, CardId id) {
    return cards.find(workspace, id).flatMap(card -> {
      if (card == null) {
        return Uni.createFrom().<Opened>nullItem();
      }
      return admission.arrived(workspace, card)
          .map(tally -> new Opened(card.board(), tally));
    });
  }

  private Uni<Handling> admittedIn(WorkspaceId workspace, BoardId board,
      ColumnId column, CapacityAdmission.Tally before) {
    return waits.oldest(workspace, board, column).flatMap(oldest -> {
      if (oldest == null) {
        return Uni.createFrom().item(handling(before));
      }
      return boards.find(workspace, board).flatMap(found -> {
        if (found == null) {
          return ignored("board not found");
        }
        return admission.admit(workspace, found, column)
            .map(tally -> handling(before.plus(tally)));
      });
    });
  }

  private static Handling handling(CapacityAdmission.Tally tally) {
    if (tally.isEmpty()) {
      return Handling.ignored("no wait to admit");
    }
    return Handling.applied("admitted=" + tally.admitted() + " settled="
        + tally.settled() + " dropped=" + tally.dropped());
  }

  private static Uni<Handling> ignored(String reason) {
    return Uni.createFrom().item(Handling.ignored(reason));
  }
}
