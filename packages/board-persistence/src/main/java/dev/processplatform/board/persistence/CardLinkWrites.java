package dev.processplatform.board.persistence;

import java.util.Set;
import java.util.HashSet;
import static dev.processplatform.board.persistence.CardActions.image;
import static dev.processplatform.board.persistence.CardActions.refusedAmong;
import static dev.processplatform.board.persistence.CardActions.revised;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.RelationChange;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * As gravações dos vínculos entre cartões: o pai, com a contagem dos filhos
 * nos pais de antes e de depois e o item {@code CHILD#} trocado de partição, e
 * a relação, com as duas pontas numa transação (ADR 0038).
 */
final class CardLinkWrites {

  private static final String NESTING_CHANGED = "O cartão ou o pai mudaram"
      + " desde a última leitura. Recarregue e tente de novo.";
  private static final String RELATION_CHANGED = "Um dos cartões da relação"
      + " mudou desde a leitura. Recarregue e tente de novo.";

  private final CardActions actions;
  private final CommandRecords records;

  CardLinkWrites(CardActions actions, CommandRecords records) {
    this.actions = actions;
    this.records = records;
  }

  Uni<Card> reparent(WorkspaceId workspace, Change<Card> change,
      Optional<CardId> previous, List<Card> parents, List<Card> path,
      CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, stored);
    List<TransactWriteItem> writes = new ArrayList<>();
    writes.add(actions.over(image, card));
    for (Card parent : parents) {
      writes.add(actions.overRevision(workspace, parent));
    }
    writes.addAll(unchangedOnPath(workspace, card, parents, path));
    int written = writes.size();
    previous.ifPresent(
        former -> writes
            .add(actions.childUnlink(workspace, former, card.id())));
    card.parent().ifPresent(
        current -> writes
            .add(actions.childLink(workspace, current, card.id())));
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CHANGED, image).on(card.board()),
            canceled -> refusedAmong(canceled, written, NESTING_CHANGED))
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  Uni<Card> relate(WorkspaceId workspace, RelationChange change,
      CommandContext context) {
    Card card = change.card().state();
    Card other = change.other().state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = image(workspace, card, stored);
    List<TransactWriteItem> writes = List.of(actions.over(image, card),
        actions.overRevision(workspace, other));
    Map<String, Revision> versions = Map.of(other.id().value(),
        other.revision().next());
    Map<String, BoardId> boards = new HashMap<>();
    boards.put(other.id().value(), other.board());
    boards.put(card.id().value(), card.board());
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CHANGED, image, versions, boards),
            canceled -> refusedAmong(canceled, writes.size(),
                RELATION_CHANGED))
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  /**
   * WHY: um item só aparece uma vez na transação, e o pai gravado já leva a
   * condição da revisão; o resto do caminho lido é só conferido.
   */
  private List<TransactWriteItem> unchangedOnPath(WorkspaceId workspace,
      Card card, List<Card> parents, List<Card> path) {
    Set<CardId> saved = new HashSet<>();
    saved.add(card.id());
    parents.forEach(parent -> saved.add(parent.id()));
    List<TransactWriteItem> checks = new ArrayList<>();
    for (Card read : path) {
      if (!saved.contains(read.id())) {
        checks.add(actions.unchanged(workspace, read));
      }
    }
    return checks;
  }
}
