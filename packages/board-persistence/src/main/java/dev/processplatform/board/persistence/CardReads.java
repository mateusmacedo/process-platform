package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardSearch;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards.ArchiveListing;
import dev.processplatform.board.core.domain.port.out.Cards.Listing;
import dev.processplatform.board.core.domain.port.out.Cards.Results;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * As leituras de cartões. A lista e os vizinhos do movimento saem do índice
 * {@code gsi1}, que o DynamoDB atualiza logo depois da escrita: um cartão
 * recém-criado ou recém-movido pode levar um instante para aparecer nela.
 */
final class CardReads {

  // WHY: a busca por palavra do título não cabe numa chave; ela lê a coluna em
  // ordem, uma página por vez, e para em MAX_READS para uma busca sem resultado
  // não ler a coluna inteira numa requisição, como a busca de pessoas do
  // access.
  static final int MAX_READS = 10;

  private final DynamoDbAsyncTable<CardItem> cards;
  private final DynamoDbAsyncTable<ChildItem> childIndex;
  private final DynamoDbAsyncTable<DelegationItem> delegations;

  CardReads(DynamoDbAsyncTable<CardItem> cards,
      DynamoDbAsyncTable<ChildItem> childIndex,
      DynamoDbAsyncTable<DelegationItem> delegations) {
    this.cards = cards;
    this.childIndex = childIndex;
    this.delegations = delegations;
  }

  Uni<Card> find(WorkspaceId workspace, CardId id) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.card(workspace, id),
            BoardTable.CARD_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> cards.getItem(request))
        .onItem().ifNotNull().transform(CardItem::toCard);
  }

  Uni<CardId> delegatedTo(WorkspaceId workspace, TaskId task) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.delegation(workspace, task),
            BoardTable.DELEGATION_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> delegations.getItem(request))
        .onItem().ifNotNull().transform(DelegationItem::toCard);
  }

  Uni<List<CardId>> children(WorkspaceId workspace, CardId parent) {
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

  Uni<List<Card>> preceding(WorkspaceId workspace, Card anchor, int limit) {
    QueryConditional before = QueryConditional
        .sortLessThan(neighborKey(workspace, anchor));
    return neighbors(QueryEnhancedRequest.builder().queryConditional(before)
        .scanIndexForward(false).limit(limit).build());
  }

  Uni<List<Card>> following(WorkspaceId workspace, Card anchor, int limit) {
    QueryConditional after = QueryConditional
        .sortGreaterThan(neighborKey(workspace, anchor));
    return neighbors(QueryEnhancedRequest.builder().queryConditional(after)
        .limit(limit).build());
  }

  Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().deferred(() -> {
      Reading reading = new Reading(workspace, listing);
      QueryEnhancedRequest.Builder first = reading.nextQuery();
      CardsCursor.decode(workspace, listing.board(), listing.column(),
          listing.cursor()).ifPresent(first::exclusiveStartKey);
      return readFrom(reading, first.build(), MAX_READS);
    });
  }

  Uni<Results> archived(WorkspaceId workspace, ArchiveListing listing) {
    String partition = BoardTable.archiveOf(workspace, listing.board());
    return Uni.createFrom().deferred(() -> {
      QueryEnhancedRequest.Builder request = QueryEnhancedRequest.builder()
          .queryConditional(
              QueryConditional.keyEqualTo(BoardTable.partition(partition)))
          .scanIndexForward(false).limit(listing.limit());
      CardsCursor.decode(workspace, partition, listing.cursor())
          .ifPresent(request::exclusiveStartKey);
      return firstPage(request.build()).map(page -> {
        List<Card> found = new ArrayList<>();
        for (CardItem item : page.items()) {
          found.add(item.toCard());
        }
        return new Results(found, CardsCursor.encode(page.lastEvaluatedKey()));
      });
    });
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

    /** A próxima leitura da coluna, limitada ao que falta para a página. */
    QueryEnhancedRequest.Builder nextQuery() {
      return QueryEnhancedRequest.builder()
          .queryConditional(QueryConditional.keyEqualTo(BoardTable.partition(
              BoardTable.cardsOf(workspace, listing.board(),
                  listing.column()))))
          .limit(remaining());
    }
  }

  private Uni<Results> readFrom(Reading reading, QueryEnhancedRequest request,
      int readsLeft) {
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
      return readFrom(reading,
          reading.nextQuery().exclusiveStartKey(next).build(), readsLeft - 1);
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
}
