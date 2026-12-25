package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.outbox.TraceParent;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.MessageSent;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.persistence.CommandRecords;
import dev.processplatform.run.persistence.DynamoReceipts;
import dev.processplatform.run.persistence.DynamoRuns;
import dev.processplatform.run.persistence.TableName;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Scope;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsResponse;

/**
 * O {@code traceparent} da mensagem enviada: o item da outbox o leva, para o
 * consumo dela por outra execução entrar no mesmo trace (ADR 0055).
 */
class MessageSentTraceTest {

  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  private static final TableName TABLE = new TableName("run-test");
  private static final String TRACE = "0af7651916cd43dd8448eb211c80319c";
  private static final String SPAN = "b7ad6b7169203331";
  private static final CommandContext CONTEXT = new CommandContext(
      Actor.system(), new IdempotencyKey("evt-1"), "hash-1", "corr-1");

  private final DynamoDbAsyncClient dynamo = mock(DynamoDbAsyncClient.class);

  private static Authorship by(String cause) {
    return new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey(cause), CLOCK.instant());
  }

  private static Change<ProcessRun> sending() {
    return ProcessRun.start(
        new StartRequest(WORKSPACE, new RunId("r-1"), new CardId("c-1"),
            new BoardId("b-1"), new BindingRef("k-buy", 3), PROCESS,
            List.of(), Trigger.COLUMN, Optional.empty()),
        Optional.of(new PublishedVersion(PROCESS, "Compras", true)),
        by("evt-start")).state().project(new MessageSent("m", "Avisar",
            "pagamento", Map.of("valor", 10)), by("evt-1"));
  }

  private Map<String, AttributeValue> savedMessage() {
    when(dynamo.transactWriteItems(any(TransactWriteItemsRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            TransactWriteItemsResponse.builder().build()));
    DynamoRuns runs = new DynamoRuns(dynamo, TABLE, new CommandRecords(
        dynamo, TABLE, new DynamoReceipts(dynamo, TABLE, CLOCK), CLOCK));

    runs.save(WORKSPACE, sending(), CONTEXT).await()
        .atMost(Duration.ofSeconds(5));

    ArgumentCaptor<TransactWriteItemsRequest> sent = ArgumentCaptor
        .forClass(TransactWriteItemsRequest.class);
    verify(dynamo).transactWriteItems(sent.capture());
    return sent.getValue().transactItems().stream()
        .map(TransactWriteItem::put).map(Put::item)
        .filter(item -> item.get("pk").s().contains("#OUTBOX#"))
        .filter(item -> "run.message-sent.v1".equals(item.get("type").s()))
        .findFirst().orElseThrow();
  }

  @Test
  void theFactOfTheSentMessageCarriesTheTraceOfWhoRecordedIt() {
    SpanContext consumed = SpanContext.create(TRACE, SPAN,
        TraceFlags.getSampled(), TraceState.getDefault());

    try (Scope ignored = Span.wrap(consumed).makeCurrent()) {
      assertEquals("00-" + TRACE + "-" + SPAN + "-01",
          savedMessage().get(TraceParent.FIELD).s());
    }
  }

  @Test
  void theFactRecordedOutsideATraceGoesWithoutIt() {
    assertFalse(savedMessage().containsKey(TraceParent.FIELD));
  }
}
