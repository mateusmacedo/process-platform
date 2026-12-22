package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * As relações do cartão, na ordem em que entraram, com a outra ponta lida
 * agora, e não como estava na relação; cada cartão e cada quadro é lido uma
 * vez, e o cartão tem no máximo {@value
 * dev.processplatform.board.core.domain.model.RelationChange#RELATIONS_MAX}
 * relações.
 */
public final class ListCardRelations {

  public record Command(WorkspaceId workspace, CardId card) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(card, "card");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Cards cards;

  public ListCardRelations(Grants grants, Boards boards, Cards cards) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.cards = Objects.requireNonNull(cards, "cards");
  }

  public Uni<List<RelatedCard>> execute(Command command) {
    WorkspaceId workspace = command.workspace();
    return grants.in(workspace)
        .invoke(granted -> granted.require(BoardPermission.READ))
        .flatMap(granted -> CardLookup.require(cards, workspace,
            command.card()))
        .flatMap(card -> related(workspace, card));
  }

  private Uni<List<RelatedCard>> related(WorkspaceId workspace, Card card) {
    if (card.relations().isEmpty()) {
      return Uni.createFrom().item(List.of());
    }
    return CardGraph.existing(cards, workspace, card.relations())
        .flatMap(others -> boardsOf(workspace, others)
            .map(found -> summaries(others, found)));
  }

  private Uni<Map<BoardId, Board>> boardsOf(WorkspaceId workspace,
      List<Card> others) {
    if (others.isEmpty()) {
      return Uni.createFrom().item(Map.of());
    }
    Set<BoardId> ids = new LinkedHashSet<>();
    for (Card other : others) {
      ids.add(other.board());
    }
    List<Uni<Optional<Board>>> reads = new ArrayList<>();
    for (BoardId id : ids) {
      reads.add(boards.find(workspace, id).map(Optional::ofNullable));
    }
    return Uni.join().all(reads).usingConcurrencyOf(CardGraph.CONCURRENCY)
        .andFailFast().map(ListCardRelations::byId);
  }

  private static Map<BoardId, Board> byId(List<Optional<Board>> found) {
    Map<BoardId, Board> byId = new HashMap<>();
    for (Optional<Board> board : found) {
      board.ifPresent(present -> byId.put(present.id(), present));
    }
    return byId;
  }

  private static List<RelatedCard> summaries(List<Card> others,
      Map<BoardId, Board> boards) {
    List<RelatedCard> summaries = new ArrayList<>();
    for (Card other : others) {
      Board board = boards.get(other.board());
      if (board != null) {
        summaries.add(RelatedCard.of(other, board));
      }
    }
    return summaries;
  }
}
