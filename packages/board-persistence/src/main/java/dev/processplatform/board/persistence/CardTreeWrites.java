package dev.processplatform.board.persistence;

import static dev.processplatform.board.persistence.CardActions.image;
import static dev.processplatform.board.persistence.CardActions.refusedAmong;
import static dev.processplatform.board.persistence.CardActions.revised;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardTreeCopy;
import dev.processplatform.board.core.domain.model.CardTreeShift;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * As gravações da árvore do cartão, que arquivar, restaurar e copiar levam
 * inteira numa transação: os cartões, as colunas, o pai da raiz e, na cópia,
 * o quadro, as contagens dos tipos e o índice dos filhos.
 */
final class CardTreeWrites {

  private static final String TREE_CHANGED = "O cartão, os descendentes, as"
      + " colunas ou o pai mudaram desde a leitura.";
  private static final String COPY_CHANGED = "O quadro, as colunas, o pai ou"
      + " os tipos mudaram desde a leitura.";

  private final CardActions actions;
  private final CommandRecords records;

  CardTreeWrites(CardActions actions, CommandRecords records) {
    this.actions = actions;
    this.records = records;
  }

  Uni<Card> shift(WorkspaceId workspace, CardTreeShift shift,
      CommandContext context) {
    Card root = shift.root().state();
    Revision rootStored = root.revision().next();
    Map<String, AttributeValue> image = image(workspace, root, rootStored);
    List<TransactWriteItem> writes = new ArrayList<>();
    List<DomainFact> facts = new ArrayList<>();
    Map<String, Revision> versions = new HashMap<>();
    Map<String, BoardId> boards = new HashMap<>();
    for (Change<Card> change : shift.cards()) {
      Card card = change.state();
      writes.add(actions.overRevision(workspace, card));
      facts.addAll(change.facts());
      versions.put(card.id().value(), card.revision().next());
      boards.put(card.id().value(), card.board());
    }
    for (Column column : shift.columns()) {
      writes.add(actions.columnOverRevision(workspace, column));
    }
    shift.parent().ifPresent(
        parent -> writes.add(actions.overRevision(workspace, parent)));
    int written = writes.size();
    shift.released().ifPresent(released -> writes
        .add(actions.childUnlink(workspace, released, root.id())));
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, facts, rootStored,
                Outcome.CHANGED, image, versions, boards).on(root.board()),
            canceled -> refusedAmong(canceled, written, TREE_CHANGED))
        .map(winner -> winner == null
            ? revised(root, rootStored)
            : winner.result(Card.class));
  }

  Uni<Card> copy(WorkspaceId workspace, CardTreeCopy copy,
      CommandContext context) {
    Card root = copy.root().state();
    Revision rootStored = root.revision().next();
    Map<String, AttributeValue> image = image(workspace, root, rootStored);
    List<TransactWriteItem> writes = new ArrayList<>();
    List<DomainFact> facts = new ArrayList<>();
    Map<String, Revision> versions = new HashMap<>();
    Map<String, BoardId> boards = new HashMap<>();
    for (Change<Card> change : copy.copies()) {
      Card card = change.state();
      Revision stored = card.revision().next();
      writes.add(actions.fresh(image(workspace, card, stored)));
      facts.addAll(change.facts());
      versions.put(card.id().value(), stored);
      boards.put(card.id().value(), card.board());
    }
    writes.add(actions.numbering(copy.board(), copy.firstNumber(),
        copy.copies().size()));
    for (Column column : copy.columns()) {
      writes.add(actions.columnOverRevision(workspace, column));
    }
    copy.parent().ifPresent(
        parent -> writes.add(actions.overRevision(workspace, parent)));
    for (Map.Entry<CardTypeId, Integer> use : byTypeId(copy.typeUses())) {
      writes.add(actions.usage(workspace, root.board(), use.getKey(),
          use.getValue()));
    }
    int written = writes.size();
    for (Change<Card> change : copy.copies()) {
      Card card = change.state();
      card.parent().ifPresent(parent -> writes
          .add(actions.childLink(workspace, parent, card.id())));
    }
    return records
        .commit(writes,
            new CommandRecords.Written(workspace, context, facts, rootStored,
                Outcome.CREATED, image, versions, boards).on(root.board()),
            canceled -> refusedAmong(canceled, written, COPY_CHANGED))
        .map(winner -> winner == null
            ? revised(root, rootStored)
            : winner.result(Card.class));
  }

  /** WHY: a ordem fixa das ações deixa a transação igual a cada tentativa. */
  private static List<Map.Entry<CardTypeId, Integer>> byTypeId(
      Map<CardTypeId, Integer> uses) {
    List<Map.Entry<CardTypeId, Integer>> ordered = new ArrayList<>(
        uses.entrySet());
    ordered.sort(Map.Entry.comparingByKey(
        Comparator.comparing(CardTypeId::value)));
    return ordered;
  }
}
