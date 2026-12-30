package dev.processplatform.process.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.mockito.ArgumentCaptor;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.GraphHash;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Revision;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.graph.domain.model.Graph;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.paginators.QueryPublisher;

/**
 * WHY: só o cliente de baixo nível é simulado, e os itens e as expressões são
 * os de verdade: o teste confere o que o adaptador manda ao DynamoDB.
 */
final class MockedDynamo {

  static final TableName TABLE = new TableName("process-test");
  static final String CONDITION_FAILED = "ConditionalCheckFailed";
  static final String CONFLICT = "TransactionConflict";
  static final String NONE = "None";
  static final Instant NOW = Instant.parse("2026-12-08T12:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  static final WorkspaceId WS = new WorkspaceId("w-1");
  static final PersonId ANA = new PersonId("p-ana");
  static final CommandContext CONTEXT = new CommandContext(ANA,
      new IdempotencyKey("key-1"), "hash-1", "path-1");
  private static final Duration PATIENCE = Duration.ofSeconds(5);

  final DynamoDbAsyncClient client = mock(DynamoDbAsyncClient.class);

  MockedDynamo() {
    when(client.queryPaginator(any(QueryRequest.class)))
        .thenAnswer(call -> new QueryPublisher(client, call.getArgument(0)));
  }

  static ProcessSummary summary(String id, String name, long revision,
      int latestVersion) {
    DraftRevision draft = new DraftRevision(new DraftRevisionId("r-" + id),
        2, ANA, NOW, GraphHash.of(Graph.empty()));
    return new ProcessSummary(
        new ProcessDefinition(new ProcessId(id), WS, name, "Descrição", false,
            2, latestVersion, new Revision(revision)),
        draft, NOW);
  }

  static <T> T await(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  /**
   * NOTE: o recibo é a última ação da transação do comando (ADR 0032); devolve
   * a imagem guardada nele. Os valores são os de {@link #CONTEXT} e o prazo é
   * de 24 horas a partir de {@link #NOW}.
   */
  static Map<String, AttributeValue> receiptImage(
      List<TransactWriteItem> actions, String kind) {
    var put = actions.getLast().put();
    Map<String, AttributeValue> item = put.item();
    assertEquals("WS#w-1#IDEMPOTENCY#p-ana#key-1", item.get("pk").s());
    assertEquals("RECEIPT", item.get("sk").s());
    assertEquals("path-1", item.get("requestHash").s());
    assertEquals("hash-1", item.get("bodyHash").s());
    assertEquals(kind, item.get("kind").s());
    assertEquals(
        String.valueOf(NOW.plus(Duration.ofHours(24)).getEpochSecond()),
        item.get("expiresAt").n());
    assertEquals("attribute_not_exists(pk) OR #expiresAt <= :now",
        put.conditionExpression());
    return item.get("result").m();
  }

  static ProcessError assertFails(Uni<?> pending) {
    return assertThrows(ProcessError.class, () -> await(pending));
  }

  static TransactionCanceledException canceled(String... codes) {
    CancellationReason[] reasons = Arrays.stream(codes)
        .map(code -> CancellationReason.builder().code(code).build())
        .toArray(CancellationReason[]::new);
    return TransactionCanceledException.builder().message("canceled")
        .cancellationReasons(reasons).build();
  }

  void reads(Map<String, AttributeValue> row) {
    GetItemResponse.Builder response = GetItemResponse.builder();
    if (row != null) {
      response.item(row);
    }
    when(client.getItem(any(GetItemRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(response.build()));
  }

  void queryPages(QueryResponse... pages) {
    Iterator<QueryResponse> next = Arrays.asList(pages).iterator();
    when(client.query(any(QueryRequest.class))).thenAnswer(
        call -> CompletableFuture.completedFuture(next.next()));
  }

  static QueryResponse page(List<Map<String, AttributeValue>> rows) {
    return QueryResponse.builder().items(rows).build();
  }

  void acceptsWrites() {
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()));
  }

  void refusesWrites(RuntimeException failure) {
    when(client.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
  }

  GetItemRequest get() {
    ArgumentCaptor<GetItemRequest> sent = ArgumentCaptor
        .forClass(GetItemRequest.class);
    verify(client).getItem(sent.capture());
    return sent.getValue();
  }

  List<QueryRequest> queries() {
    ArgumentCaptor<QueryRequest> sent = ArgumentCaptor
        .forClass(QueryRequest.class);
    verify(client, atLeastOnce()).query(sent.capture());
    return sent.getAllValues();
  }

  TransactWriteItemsRequest transaction() {
    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(client).transactWriteItems(sent.capture());
    return sent.getValue();
  }
}
