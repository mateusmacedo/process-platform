package dev.playground.board.adapters.out.persistence;

import dev.playground.board.config.BoardConfig;
import dev.playground.board.core.BoardError;
import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.Card;
import dev.playground.board.core.domain.model.CardId;
import dev.playground.board.core.domain.model.CardSearch;
import dev.playground.board.core.domain.model.Column;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Cards;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.PutItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * NOTE: a criação é uma transação com o cartão, que ainda não pode existir; o
 * quadro, com o número seguinte (na condição de que o gravado ainda seja o do
 * cartão) e mais um em {@code cardCount}, sem tocar na revisão nem na
 * configuração dele; e a coluna inteira, com a condição da revisão lida. A
 * edição grava o cartão inteiro, com a condição da revisão lida. A lista sai do
 * índice {@code gsi1}, que o DynamoDB atualiza logo depois da escrita: um
 * cartão recém-criado pode levar um instante para aparecer nela.
 */
@ApplicationScoped
public class DynamoCards implements Cards {

  // WHY: a busca por palavra do título não cabe numa chave; ela lê a coluna em
  // ordem, uma página por vez, e para em MAX_READS para uma busca sem resultado
  // não ler a coluna inteira numa requisição, como a busca de pessoas do
  // access.
  static final int MAX_READS = 10;

  private static final String CARD_CHANGED = "O cartão mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String BOARD_CHANGED = "O quadro ou a coluna mudaram"
      + " desde a leitura.";
  private static final TableSchema<CardItem> CARD_SCHEMA = TableSchema
      .fromBean(CardItem.class);
  private static final TableSchema<ColumnItem> COLUMN_SCHEMA = TableSchema
      .fromBean(ColumnItem.class);

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoDbAsyncTable<CardItem> cards;

  DynamoCards(DynamoDbEnhancedAsyncClient client, DynamoDbAsyncClient dynamo,
      BoardConfig config) {
    this.dynamo = dynamo;
    this.table = config.tableName();
    this.cards = client.table(config.tableName(), CARD_SCHEMA);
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
  public Uni<Card> create(NewCard creation) {
    WorkspaceId workspace = creation.board().workspace();
    Card card = creation.card();
    Column column = creation.column();
    Revision cardStored = card.revision().next();
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(
            put(CARD_SCHEMA.itemToMap(
                CardItem.of(workspace, card, cardStored), true),
                BoardTable.ABSENT),
            numbering(creation.board(), card.number()),
            put(COLUMN_SCHEMA.itemToMap(ColumnItem.of(workspace, column,
                column.revision().next()), true),
                BoardTable.revisionIs(column.revision().value())))
        .build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .onFailure(TransactionCanceledException.class)
        .transform(canceled -> BoardError.preconditionFailed(BOARD_CHANGED))
        .replaceWith(revised(card, cardStored));
  }

  @Override
  public Uni<Card> save(WorkspaceId workspace, Card card) {
    Revision stored = card.revision().next();
    PutItemEnhancedRequest<CardItem> request = PutItemEnhancedRequest
        .builder(CardItem.class).item(CardItem.of(workspace, card, stored))
        .conditionExpression(BoardTable.revisionIs(card.revision().value()))
        .build();
    return Uni.createFrom().completionStage(() -> cards.putItem(request))
        .onFailure(ConditionalCheckFailedException.class)
        .transform(stale -> BoardError.preconditionFailed(CARD_CHANGED))
        .replaceWith(revised(card, stored));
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

  // NOTE: a condição de item ausente não tem nomes nem valores; o mapa nulo não
  // vai no pedido, porque o DynamoDB recusaria um mapa vazio.
  private TransactWriteItem put(Map<String, AttributeValue> item,
      Expression condition) {
    return TransactWriteItem.builder().put(Put.builder().tableName(table)
        .item(item).conditionExpression(condition.expression())
        .expressionAttributeNames(condition.expressionNames())
        .expressionAttributeValues(condition.expressionValues()).build())
        .build();
  }

  private static Card revised(Card card, Revision stored) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.assignee(), card.parent(), stored);
  }
}
