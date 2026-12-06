package dev.playground.board.adapters.out.persistence;

import dev.playground.board.config.BoardConfig;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardMove;
import dev.playground.board.core.domain.model.CardSearch;
import dev.playground.board.core.domain.model.CardTypeId;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.CommandContext;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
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
 * inteiro e com a condição da revisão lida. A lista e os vizinhos do movimento
 * saem do índice {@code gsi1}, que o DynamoDB atualiza logo depois da escrita:
 * um cartão recém-criado ou recém-movido pode levar um instante para aparecer
 * nela.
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
  private static final String BOARD_CHANGED = "O quadro ou a coluna mudaram"
      + " desde a leitura.";
  private static final String TYPE_CHANGED = "O cartão ou o tipo mudaram"
      + " desde a última leitura. Recarregue e tente de novo.";
  private static final String MOVE_CHANGED = "O cartão, as colunas ou os"
      + " vizinhos mudaram desde a leitura.";
  private static final TableSchema<CardItem> CARD_SCHEMA = TableSchema
      .fromBean(CardItem.class);
  private static final TableSchema<ColumnItem> COLUMN_SCHEMA = TableSchema
      .fromBean(ColumnItem.class);

  private final String table;
  private final DynamoDbAsyncTable<CardItem> cards;
  private final CommandRecords records;

  DynamoCards(DynamoDbEnhancedAsyncClient client, BoardConfig config,
      CommandRecords records) {
    this.table = config.tableName();
    this.cards = client.table(config.tableName(), CARD_SCHEMA);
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
    List<TransactWriteItem> actions = List.of(
        BoardTable.put(table, image, BoardTable.ABSENT),
        numbering(creation.board(), card.number()),
        BoardTable.put(table,
            COLUMN_SCHEMA.itemToMap(ColumnItem.of(workspace, column,
                column.revision().next()), true),
            BoardTable.revisionIs(column.revision().value())));
    return records
        .commit(actions,
            new CommandRecords.Written(workspace, context,
                creation.card().facts(), cardStored, Outcome.CREATED, image),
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
      actions.add(BoardTable.put(table,
          CARD_SCHEMA.itemToMap(CardItem.of(workspace, neighbor,
              neighbor.revision().next()), true),
          BoardTable.revisionIs(neighbor.revision().value())));
    }
    int moved = actions.size();
    return records
        .commit(actions,
            new CommandRecords.Written(workspace, context, move.card().facts(),
                cardStored, Outcome.CHANGED, image),
            canceled -> movementRefusal(canceled, moved))
        .map(winner -> winner == null
            ? revised(card, cardStored)
            : winner.result(Card.class));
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
            canceled -> retypeRefusal(canceled, written))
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

  private static Throwable retypeRefusal(
      TransactionCanceledException canceled, int written) {
    for (int action = 0; action < written; action++) {
      if (BoardTable.refusedAt(canceled, action)) {
        return BoardError.preconditionFailed(TYPE_CHANGED);
      }
    }
    return canceled;
  }

  private static Throwable movementRefusal(
      TransactionCanceledException canceled, int moved) {
    for (int action = 0; action < moved; action++) {
      if (BoardTable.refusedAt(canceled, action)) {
        return BoardError.preconditionFailed(MOVE_CHANGED);
      }
    }
    return canceled;
  }

  private TransactWriteItem numbering(Board counted, long number) {
    return TransactWriteItem.builder().update(Update.builder()
        .tableName(table)
        .key(Map.of("pk",
            AttributeValue
                .fromS(BoardTable.board(counted.workspace(), counted.id())),
            "sk", AttributeValue.fromS(BoardTable.BOARD)))
        .updateExpression("SET #nextNumber = :next ADD #cardCount :one")
        .conditionExpression("#nextNumber = :number")
        .expressionAttributeNames(
            Map.of("#nextNumber", "nextNumber", "#cardCount", "cardCount"))
        .expressionAttributeValues(Map.of(":next",
            AttributeValue.fromN(Long.toString(counted.nextNumber())), ":one",
            AttributeValue.fromN("1"), ":number",
            AttributeValue.fromN(Long.toString(number))))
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
        card.assignee(), card.parent(), card.attachments(), stored);
  }
}
