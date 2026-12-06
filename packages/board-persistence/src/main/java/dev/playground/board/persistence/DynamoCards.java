package dev.playground.board.persistence;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardMove;
import dev.playground.board.core.domain.model.CardSearch;
import dev.playground.board.core.domain.model.CardTreeCopy;
import dev.playground.board.core.domain.model.CardTreeShift;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.DomainFact;
import dev.playground.board.core.domain.model.RelationChange;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * NOTE: toda gravação passa pelo {@link CommandRecords}, que junta à transação
 * o recibo, a outbox e o histórico do cartão. A criação grava o cartão, que
 * ainda não pode existir; o
 * quadro, com o número seguinte (na condição de que o gravado ainda seja o do
 * cartão) e mais um em {@code cardCount}, sem tocar na revisão nem na
 * configuração dele; e a coluna inteira, com a condição da revisão lida. A
 * edição grava o cartão inteiro, com a condição da revisão lida. O movimento
 * grava o cartão, as colunas que mudaram e os vizinhos reposicionados, cada um
 * inteiro e com a condição da revisão lida; o pai do cartão que nasce filho,
 * muda de coluna ou troca de pai entra do mesmo jeito, com a contagem dos
 * filhos, e os bloqueadores conferidos pelo movimento entram só como condição
 * da revisão, sem gravação. A lista e os vizinhos do movimento
 * saem do índice {@code gsi1}, que o DynamoDB atualiza logo depois da escrita:
 * um cartão recém-criado ou recém-movido pode levar um instante para aparecer
 * nela. Quem liga um filho a um pai grava junto o item {@code CHILD#} dele na
 * partição do pai ({@link ChildItem}), e quem o solta o apaga; arquivar,
 * restaurar e copiar gravam a árvore inteira numa transação.
 */
@ApplicationScoped
public class DynamoCards implements Cards {

  // WHY: a busca por palavra do título não cabe numa chave; ela lê a coluna em
  // ordem, uma página por vez, e para em MAX_READS para uma busca sem resultado
  // não ler a coluna inteira numa requisição, como a busca de pessoas do
  // access.
  static final int MAX_READS = 10;
  private static final int CARD_ACTION = 0;

  private static final String CARD_CHANGED = "O cartão mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String BOARD_CHANGED = "O quadro, a coluna ou o pai"
      + " mudaram desde a leitura.";
  private static final String NESTING_CHANGED = "O cartão ou o pai mudaram"
      + " desde a última leitura. Recarregue e tente de novo.";
  private static final String TYPE_CHANGED = "O cartão ou o tipo mudaram"
      + " desde a última leitura. Recarregue e tente de novo.";
  private static final String MOVE_CHANGED = "O cartão, as colunas ou os"
      + " vizinhos mudaram desde a leitura.";
  private static final String TREE_CHANGED = "O cartão, os descendentes, as"
      + " colunas ou o pai mudaram desde a leitura.";
  private static final String COPY_CHANGED = "O quadro, as colunas, o pai ou"
      + " os tipos mudaram desde a leitura.";
  private static final String RELATION_CHANGED = "Um dos cartões da relação"
      + " mudou desde a leitura. Recarregue e tente de novo.";
  private static final TableSchema<CardItem> CARD_SCHEMA = TableSchema
      .fromBean(CardItem.class);
  private static final TableSchema<ColumnItem> COLUMN_SCHEMA = TableSchema
      .fromBean(ColumnItem.class);
  private static final TableSchema<ChildItem> CHILD_SCHEMA = TableSchema
      .fromBean(ChildItem.class);

  private final String table;
  private final DynamoDbAsyncTable<CardItem> cards;
  private final DynamoDbAsyncTable<ChildItem> childIndex;
  private final CommandRecords records;

  public DynamoCards(DynamoDbEnhancedAsyncClient client, TableName tableName,
      CommandRecords records) {
    this.table = tableName.value();
    this.cards = client.table(tableName.value(), CARD_SCHEMA);
    this.childIndex = client.table(tableName.value(), CHILD_SCHEMA);
    this.records = records;
  }

  @Override
  public Uni<Card> find(WorkspaceId workspace, CardId id) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.card(workspace, id), BoardTable.CARD))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> cards.getItem(request))
        .onItem().ifNotNull().transform(CardItem::toCard);
  }

  @Override
  public Uni<Card> create(NewCard creation, CommandContext context) {
    WorkspaceId workspace = creation.board().workspace();
    Card card = creation.card().state();
    Column column = creation.column();
    Revision cardStored = card.revision().next();
    Map<String, AttributeValue> image = CARD_SCHEMA
        .itemToMap(CardItem.of(workspace, card, cardStored), true);
    List<TransactWriteItem> actions = new ArrayList<>(List.of(
        BoardTable.put(table, image, BoardTable.ABSENT),
        numbering(creation.board(), card.number(), 1),
        BoardTable.put(table,
            COLUMN_SCHEMA.itemToMap(ColumnItem.of(workspace, column,
                column.revision().next()), true),
            BoardTable.revisionIs(column.revision().value()))));
    List<DomainFact> facts = new ArrayList<>(creation.card().facts());
    Map<String, Revision> versions = new HashMap<>();
    creation.parent().ifPresent(parent -> {
      Card counted = parent.state();
      actions.add(overRevision(workspace, counted));
      actions.add(childLink(workspace, counted.id(), card.id()));
      facts.addAll(parent.facts());
      versions.put(counted.id().value(), counted.revision().next());
    });
    return records
        .commit(actions,
            new CommandRecords.Written(workspace, context, facts, cardStored,
                Outcome.CREATED, image, versions),
            canceled -> BoardError.preconditionFailed(BOARD_CHANGED))
        .map(winner -> winner == null
            ? revised(card, cardStored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<Card> save(WorkspaceId workspace, Change<Card> change,
      CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = CARD_SCHEMA
        .itemToMap(CardItem.of(workspace, card, stored), true);
    TransactWriteItem write = BoardTable.put(table, image,
        BoardTable.revisionIs(card.revision().value()));
    return records
        .commit(List.of(write),
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CHANGED, image),
            DynamoCards::refusal)
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<List<Card>> preceding(WorkspaceId workspace, Card anchor,
      int limit) {
    QueryConditional before = QueryConditional
        .sortLessThan(neighborKey(workspace, anchor));
    return neighbors(QueryEnhancedRequest.builder().queryConditional(before)
        .scanIndexForward(false).limit(limit).build());
  }

  @Override
  public Uni<List<Card>> following(WorkspaceId workspace, Card anchor,
      int limit) {
    QueryConditional after = QueryConditional
        .sortGreaterThan(neighborKey(workspace, anchor));
    return neighbors(QueryEnhancedRequest.builder().queryConditional(after)
        .limit(limit).build());
  }

  @Override
  public Uni<Card> move(WorkspaceId workspace, CardMove move,
      CommandContext context) {
    Card card = move.card().state();
    Revision cardStored = card.revision().next();
    Map<String, AttributeValue> image = CARD_SCHEMA
        .itemToMap(CardItem.of(workspace, card, cardStored), true);
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(BoardTable.put(table, image,
        BoardTable.revisionIs(card.revision().value())));
    for (Column column : move.columns()) {
      actions.add(BoardTable.put(table,
          COLUMN_SCHEMA.itemToMap(
              ColumnItem.of(workspace, column, column.revision().next()), true),
          BoardTable.revisionIs(column.revision().value())));
    }
    for (Card neighbor : move.shifted()) {
      actions.add(overRevision(workspace, neighbor));
    }
    move.parent()
        .ifPresent(parent -> actions.add(overRevision(workspace, parent)));
    for (Card guard : move.guards()) {
      actions.add(BoardTable.check(table,
          BoardTable.keyOf(BoardTable.card(workspace, guard.id()),
              BoardTable.CARD),
          BoardTable.revisionIs(guard.revision().value())));
    }
    int moved = actions.size();
    return records
        .commit(actions,
            new CommandRecords.Written(workspace, context, move.card().facts(),
                cardStored, Outcome.CHANGED, image),
            canceled -> refusedAmong(canceled, moved, MOVE_CHANGED))
        .map(winner -> winner == null
            ? revised(card, cardStored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<Card> reparent(WorkspaceId workspace, Change<Card> change,
      Optional<CardId> previous, List<Card> parents,
      CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = CARD_SCHEMA
        .itemToMap(CardItem.of(workspace, card, stored), true);
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(BoardTable.put(table, image,
        BoardTable.revisionIs(card.revision().value())));
    for (Card parent : parents) {
      actions.add(overRevision(workspace, parent));
    }
    int written = actions.size();
    previous.ifPresent(
        former -> actions.add(childUnlink(workspace, former, card.id())));
    card.parent()
        .ifPresent(current -> actions.add(childLink(workspace, current,
            card.id())));
    return records
        .commit(actions,
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CHANGED, image),
            canceled -> refusedAmong(canceled, written, NESTING_CHANGED))
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<Card> relate(WorkspaceId workspace, RelationChange change,
      CommandContext context) {
    Card card = change.card().state();
    Card other = change.other().state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = CARD_SCHEMA
        .itemToMap(CardItem.of(workspace, card, stored), true);
    List<TransactWriteItem> actions = List.of(
        BoardTable.put(table, image,
            BoardTable.revisionIs(card.revision().value())),
        overRevision(workspace, other));
    Map<String, Revision> versions = Map.of(other.id().value(),
        other.revision().next());
    return records
        .commit(actions,
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CHANGED, image, versions),
            canceled -> refusedAmong(canceled, actions.size(),
                RELATION_CHANGED))
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<List<CardId>> children(WorkspaceId workspace, CardId parent) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortBeginsWith(BoardTable.key(
            BoardTable.card(workspace, parent), BoardTable.CHILD_PREFIX)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> {
      List<CardId> found = new ArrayList<>();
      return childIndex.query(request).items()
          .subscribe(item -> found.add(item.toChild()))
          .thenApply(done -> found);
    });
  }

  @Override
  public Uni<Card> shift(WorkspaceId workspace, CardTreeShift shift,
      CommandContext context) {
    Card root = shift.root().state();
    Revision rootStored = root.revision().next();
    Map<String, AttributeValue> image = CARD_SCHEMA
        .itemToMap(CardItem.of(workspace, root, rootStored), true);
    List<TransactWriteItem> actions = new ArrayList<>();
    List<DomainFact> facts = new ArrayList<>();
    Map<String, Revision> versions = new HashMap<>();
    for (Change<Card> change : shift.cards()) {
      Card card = change.state();
      actions.add(overRevision(workspace, card));
      facts.addAll(change.facts());
      versions.put(card.id().value(), card.revision().next());
    }
    for (Column column : shift.columns()) {
      actions.add(columnOverRevision(workspace, column));
    }
    shift.parent()
        .ifPresent(parent -> actions.add(overRevision(workspace, parent)));
    int written = actions.size();
    shift.released().ifPresent(
        released -> actions.add(childUnlink(workspace, released, root.id())));
    return records
        .commit(actions,
            new CommandRecords.Written(workspace, context, facts, rootStored,
                Outcome.CHANGED, image, versions),
            canceled -> refusedAmong(canceled, written, TREE_CHANGED))
        .map(winner -> winner == null
            ? revised(root, rootStored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<Card> copy(WorkspaceId workspace, CardTreeCopy copy,
      CommandContext context) {
    Card root = copy.root().state();
    Revision rootStored = root.revision().next();
    Map<String, AttributeValue> image = CARD_SCHEMA
        .itemToMap(CardItem.of(workspace, root, rootStored), true);
    List<TransactWriteItem> actions = new ArrayList<>();
    List<DomainFact> facts = new ArrayList<>();
    Map<String, Revision> versions = new HashMap<>();
    for (Change<Card> change : copy.copies()) {
      Card card = change.state();
      Revision stored = card.revision().next();
      actions.add(BoardTable.put(table,
          CARD_SCHEMA.itemToMap(CardItem.of(workspace, card, stored), true),
          BoardTable.ABSENT));
      facts.addAll(change.facts());
      versions.put(card.id().value(), stored);
    }
    actions.add(numbering(copy.board(), copy.firstNumber(),
        copy.copies().size()));
    for (Column column : copy.columns()) {
      actions.add(columnOverRevision(workspace, column));
    }
    copy.parent()
        .ifPresent(parent -> actions.add(overRevision(workspace, parent)));
    for (Map.Entry<CardTypeId, Integer> use : byTypeId(copy.typeUses())) {
      actions.add(usage(workspace, root.board(), use.getKey(), use.getValue()));
    }
    int written = actions.size();
    for (Change<Card> change : copy.copies()) {
      Card card = change.state();
      card.parent().ifPresent(
          parent -> actions.add(childLink(workspace, parent, card.id())));
    }
    return records
        .commit(actions,
            new CommandRecords.Written(workspace, context, facts, rootStored,
                Outcome.CREATED, image, versions),
            canceled -> refusedAmong(canceled, written, COPY_CHANGED))
        .map(winner -> winner == null
            ? revised(root, rootStored)
            : winner.result(Card.class));
  }

  @Override
  public Uni<Results> archived(WorkspaceId workspace,
      ArchiveListing listing) {
    String partition = BoardTable.archiveOf(workspace, listing.board());
    return Uni.createFrom().deferred(() -> {
      QueryEnhancedRequest request = QueryEnhancedRequest.builder()
          .queryConditional(
              QueryConditional.keyEqualTo(BoardTable.partition(partition)))
          .scanIndexForward(false).limit(listing.limit())
          .exclusiveStartKey(
              CardsCursor.decode(workspace, partition, listing.cursor()))
          .build();
      return firstPage(request).map(page -> {
        List<Card> found = new ArrayList<>();
        for (CardItem item : page.items()) {
          found.add(item.toCard());
        }
        return new Results(found, CardsCursor.encode(page.lastEvaluatedKey()));
      });
    });
  }

  private TransactWriteItem childLink(WorkspaceId workspace, CardId parent,
      CardId child) {
    return BoardTable.put(table, CHILD_SCHEMA
        .itemToMap(ChildItem.of(workspace, parent, child), true), null);
  }

  private TransactWriteItem childUnlink(WorkspaceId workspace, CardId parent,
      CardId child) {
    return BoardTable.delete(table, BoardTable
        .keyOf(BoardTable.card(workspace, parent), BoardTable.child(child)),
        null);
  }

  /** A coluna inteira com a revisão seguinte, sobre a revisão lida. */
  private TransactWriteItem columnOverRevision(WorkspaceId workspace,
      Column column) {
    return BoardTable.put(table,
        COLUMN_SCHEMA.itemToMap(
            ColumnItem.of(workspace, column, column.revision().next()), true),
        BoardTable.revisionIs(column.revision().value()));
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

  /** O cartão inteiro com a revisão seguinte, sobre a revisão lida. */
  private TransactWriteItem overRevision(WorkspaceId workspace, Card card) {
    return BoardTable.put(table,
        CARD_SCHEMA.itemToMap(
            CardItem.of(workspace, card, card.revision().next()), true),
        BoardTable.revisionIs(card.revision().value()));
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom()
        .deferred(() -> readFrom(new Reading(workspace, listing),
            CardsCursor.decode(workspace, listing.board(), listing.column(),
                listing.cursor()),
            MAX_READS));
  }

  private record Reading(WorkspaceId workspace, Listing listing,
      List<Card> found) {

    Reading(WorkspaceId workspace, Listing listing) {
      this(workspace, listing, new ArrayList<>());
    }

    int remaining() {
      return listing.limit() - found.size();
    }

    CardSearch search() {
      return listing.search();
    }
  }

  private Uni<Results> readFrom(Reading reading,
      Map<String, AttributeValue> start, int readsLeft) {
    Listing listing = reading.listing();
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.keyEqualTo(BoardTable.partition(
            BoardTable.cardsOf(reading.workspace(), listing.board(),
                listing.column()))))
        .limit(reading.remaining()).exclusiveStartKey(start).build();
    return firstPage(request).flatMap(page -> {
      for (CardItem item : page.items()) {
        Card card = item.toCard();
        if (reading.search().matches(card)) {
          reading.found().add(card);
        }
      }
      Map<String, AttributeValue> next = page.lastEvaluatedKey();
      boolean exhausted = next == null || next.isEmpty();
      if (exhausted || reading.remaining() == 0 || readsLeft == 1) {
        return Uni.createFrom().item(
            new Results(reading.found(), CardsCursor.encode(next)));
      }
      return readFrom(reading, next, readsLeft - 1);
    });
  }

  private Uni<Page<CardItem>> firstPage(QueryEnhancedRequest request) {
    return Uni.createFrom().completionStage(() -> {
      List<Page<CardItem>> pages = new ArrayList<>(1);
      return cards.index(BoardTable.BY_COLUMN_INDEX).query(request).limit(1)
          .subscribe(pages::add).thenApply(done -> pages.get(0));
    });
  }

  private static Key neighborKey(WorkspaceId workspace, Card anchor) {
    return Key.builder()
        .partitionValue(
            BoardTable.cardsOf(workspace, anchor.board(), anchor.column()))
        .sortValue(BoardTable.cardInColumn(anchor.position(), anchor.id()))
        .build();
  }

  private Uni<List<Card>> neighbors(QueryEnhancedRequest request) {
    return firstPage(request).map(page -> {
      List<Card> found = new ArrayList<>();
      for (CardItem item : page.items()) {
        found.add(item.toCard());
      }
      return found;
    });
  }

  @Override
  public Uni<Card> retype(WorkspaceId workspace, Change<Card> change,
      Optional<CardTypeId> previous, CommandContext context) {
    Card card = change.state();
    Revision stored = card.revision().next();
    Map<String, AttributeValue> image = CARD_SCHEMA
        .itemToMap(CardItem.of(workspace, card, stored), true);
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(BoardTable.put(table, image,
        BoardTable.revisionIs(card.revision().value())));
    if (!previous.equals(card.type())) {
      card.type().ifPresent(
          type -> actions.add(usage(workspace, card.board(), type, 1)));
      previous.ifPresent(
          type -> actions.add(usage(workspace, card.board(), type, -1)));
    }
    int written = actions.size();
    return records
        .commit(actions,
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, Outcome.CHANGED, image),
            canceled -> refusedAmong(canceled, written, TYPE_CHANGED))
        .map(winner -> winner == null
            ? revised(card, stored)
            : winner.result(Card.class));
  }

  /**
   * Soma {@code delta} à contagem de cartões do tipo, sem trocar a revisão
   * dele; o tipo precisa existir, para a soma não criar um item solto.
   */
  private TransactWriteItem usage(WorkspaceId workspace,
      BoardId board, CardTypeId type,
      int delta) {
    return TransactWriteItem.builder().update(Update.builder()
        .tableName(table)
        .key(BoardTable.keyOf(BoardTable.board(workspace, board),
            BoardTable.cardType(type)))
        .updateExpression("ADD #usage :delta")
        .conditionExpression("attribute_exists(pk)")
        .expressionAttributeNames(Map.of("#usage", "usage"))
        .expressionAttributeValues(
            Map.of(":delta", AttributeValue.fromN(Integer.toString(delta))))
        .build()).build();
  }

  private static Throwable refusedAmong(TransactionCanceledException canceled,
      int written, String message) {
    for (int action = 0; action < written; action++) {
      if (BoardTable.refusedAt(canceled, action)) {
        return BoardError.preconditionFailed(message);
      }
    }
    return canceled;
  }

  private TransactWriteItem numbering(Board counted, long firstNumber,
      int count) {
    return TransactWriteItem.builder().update(Update.builder()
        .tableName(table)
        .key(Map.of("pk",
            AttributeValue
                .fromS(BoardTable.board(counted.workspace(), counted.id())),
            "sk", AttributeValue.fromS(BoardTable.BOARD)))
        .updateExpression("SET #nextNumber = :next ADD #cardCount :count")
        .conditionExpression("#nextNumber = :number")
        .expressionAttributeNames(
            Map.of("#nextNumber", "nextNumber", "#cardCount", "cardCount"))
        .expressionAttributeValues(Map.of(":next",
            AttributeValue.fromN(Long.toString(counted.nextNumber())),
            ":count", AttributeValue.fromN(Integer.toString(count)), ":number",
            AttributeValue.fromN(Long.toString(firstNumber))))
        .build()).build();
  }

  private static Throwable refusal(TransactionCanceledException canceled) {
    if (BoardTable.refusedAt(canceled, CARD_ACTION)) {
      return BoardError.preconditionFailed(CARD_CHANGED);
    }
    return canceled;
  }

  private static Card revised(Card card, Revision stored) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(),
        card.attachments(), card.archival(), stored, card.legacy());
  }
}
