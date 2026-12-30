package dev.processplatform.board.consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.processplatform.board.consumer.adapters.in.queue.CommandsHandler;
import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.persistence.CommandRecords;
import dev.processplatform.board.persistence.DynamoBoards;
import dev.processplatform.board.persistence.DynamoReceipts;
import dev.processplatform.board.persistence.TableName;
import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.StreamChanges;
import dev.processplatform.outbox.StreamRecord;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O trace das mensagens no consumidor no ar, com o cliente assíncrono do
 * DynamoDB contra um servidor local, que também faz de Collector que recebe o
 * envio e nunca responde.
 */
@QuarkusTest
@TestProfile(MessageTracingTest.TracedProfile.class)
class MessageTracingTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  private static final String ORIGIN = "00-" + TRACE_ID
      + "-00f067aa0ba902b7-01";
  private static final String MILESTONE = "card.milestone-requested.v1";
  private static final Duration PATIENCE = Duration.ofSeconds(10);

  @Inject
  RecordedSpans recorded;

  @Inject
  DynamoDbAsyncClient dynamo;

  @Inject
  StreamChanges changes;

  @ConfigProperty(name = "quarkus.dynamodb.endpoint-override")
  String server;

  @Test
  void keepsTheContextOfEachMessageInItsOwnOutboxItem() {
    AtomicReference<String> writer = new AtomicReference<>();

    String traced = writtenWithin(
        MessageSpan.process("card.moved.v1", Optional.empty()), "b-traced",
        writer);
    String untraced = writtenWithin(MessageSpan.none(), "b-untraced", writer);
    String next = writtenWithin(
        MessageSpan.process("card.created.v1", Optional.empty()), "b-next",
        writer);

    assertNotEquals(Thread.currentThread().getName(), writer.get());
    assertTrue(traced.contains(traceparentOf("process card.moved.v1")), traced);
    assertFalse(untraced.contains("traceparent"), untraced);
    assertTrue(next.contains(traceparentOf("process card.created.v1")), next);
  }

  private String writtenWithin(MessageSpan message, String board,
      AtomicReference<String> writer) {
    try (message) {
      writeAfterARead(board, writer);
      return lastWrite();
    }
  }

  private String traceparentOf(String name) {
    SpanData span = lastSpan(name);
    return "\"traceparent\":{\"S\":\"00-" + span.getTraceId() + "-"
        + span.getSpanId() + "-"
        + span.getSpanContext().getTraceFlags().asHex() + "\"";
  }

  @Test
  void marksOnlyTheMessageThatFailedAndLinksEachToItsOrigin()
      throws IOException {
    CommandsHandler handler = new CommandsHandler(JSON, message -> {
      if ("e-fails".equals(message.eventId())) {
        return Uni.createFrom().failure(new IllegalStateException("down"));
      }
      return Uni.createFrom()
          .item(new Handling(Handling.Kind.APPLIED, "applied"));
    });
    int before = recorded.all().size();

    JsonNode response = handle(handler,
        delivery("m-1", event("e-1", ORIGIN)),
        delivery("m-2", event("e-fails", "lixo")),
        delivery("m-3", event("e-1", ORIGIN)), delivery("m-4", "não é JSON"));

    assertEquals(List.of("m-2", "m-4"), response.path("batchItemFailures")
        .findValuesAsText("itemIdentifier"));
    List<SpanData> spans = recorded.all().subList(before,
        recorded.all().size());
    assertEquals(List.of("process " + MILESTONE, "process " + MILESTONE,
        "process " + MILESTONE, "process unknown"),
        spans.stream().map(SpanData::getName).toList());
    assertEquals(List.of(StatusCode.UNSET, StatusCode.ERROR,
        StatusCode.UNSET, StatusCode.ERROR),
        spans.stream().map(span -> span.getStatus().getStatusCode()).toList());
    assertEquals(List.of(1, 0, 1, 0),
        spans.stream().map(span -> span.getLinks().size()).toList());
    assertEquals(TRACE_ID,
        spans.get(0).getLinks().get(0).getSpanContext().getTraceId());
    for (SpanData cleaned : spans) {
      SpanData span = recorded.asProduced(cleaned);
      String content = span.getName() + span.getAttributes()
          + span.getLinks().stream()
              .map(link -> link.getAttributes().toString())
              .toList();
      assertFalse(content.contains("e-1") || content.contains("w-1"), content);
    }
  }

  @Test
  void tracesOnlyTheOutboxFactsThatTheStreamHandles() {
    assertEquals(Optional.of("card.moved.v1"),
        changes.tracedType(inserted("WS#w-1#OUTBOX#e-1", "card.moved.v1")));
    assertEquals(Optional.empty(),
        changes.tracedType(inserted("WS#w-1#OUTBOX#e-1", "card.created.v2")));
    assertEquals(Optional.empty(),
        changes.tracedType(inserted("WS#w-1#CARD#c-1", "card.moved.v1")));
  }

  private static StreamRecord inserted(String partition, String type) {
    ObjectNode image = JSON.createObjectNode();
    image.putObject("pk").put("S", partition);
    image.putObject("sk").put("S", "EVENT");
    image.putObject("type").put("S", type);
    return new StreamRecord("1", "INSERT", image);
  }

  private void writeAfterARead(String board, AtomicReference<String> writer) {
    TableName table = new TableName("board-test");
    Clock clock = Clock.systemUTC();
    DynamoBoards boards = new DynamoBoards(
        DynamoDbEnhancedAsyncClient.builder().dynamoDbClient(dynamo).build(),
        table, new CommandRecords(dynamo, table,
            new DynamoReceipts(dynamo, table, clock), clock));
    Authorship by = new Authorship(new WorkspaceId("w-1"),
        Actor.of(new PersonId("p-ana")), Instant.now());
    CommandContext context = new CommandContext(by.actor(),
        new IdempotencyKey("key-" + board), "hash", "req-1");
    Uni.createFrom()
        .completionStage(() -> dynamo.getItem(read -> read
            .tableName("board-test")
            .key(Map.of("pk", AttributeValue.fromS("p")))))
        .flatMap(found -> {
          writer.set(Thread.currentThread().getName());
          return boards.create(Board.create(new BoardId(board), "Compras",
              CodePrefix.standard(), by), context);
        }).await().atMost(PATIENCE);
  }

  private String lastWrite() {
    return call("/last-write");
  }

  private SpanData lastSpan(String name) {
    return recorded.all().stream().filter(span -> span.getName().equals(name))
        .reduce((first, second) -> second).orElseThrow();
  }

  private String call(String path) {
    try (HttpClient client = HttpClient.newHttpClient()) {
      return client.send(
          HttpRequest.newBuilder(URI.create(server + path)).build(),
          HttpResponse.BodyHandlers.ofString()).body();
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }

  private static ObjectNode event(String eventId, String traceparent) {
    ObjectNode event = JSON.createObjectNode().put("detail-type", MILESTONE);
    ObjectNode detail = event.putObject("detail").put("eventId", eventId)
        .put("workspaceId", "w-1").put("correlationId", "corr-1")
        .put("traceparent", traceparent);
    detail.putObject("body").put("cardId", "c-1");
    return event;
  }

  private static ObjectNode delivery(String messageId, ObjectNode body) {
    return delivery(messageId, body.toString());
  }

  private static ObjectNode delivery(String messageId, String body) {
    return JSON.createObjectNode().put("messageId", messageId).put("body",
        body);
  }

  private static JsonNode handle(CommandsHandler handler,
      ObjectNode... records) throws IOException {
    ObjectNode batch = JSON.createObjectNode();
    ArrayNode all = batch.putArray("Records");
    for (ObjectNode sqsRecord : records) {
      all.add(sqsRecord);
    }
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        batch.toString().getBytes(StandardCharsets.UTF_8)), output, null);
    return JSON.readTree(output.toByteArray());
  }

  public static final class TracedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      String server = FakeAws.serve();
      return Map.of("quarkus.dynamodb.endpoint-override", server,
          "quarkus.dynamodb.aws.region", "us-east-1",
          "quarkus.dynamodb.aws.credentials.type", "static",
          "quarkus.dynamodb.aws.credentials.static-provider.access-key-id",
          "test",
          "quarkus.dynamodb.aws.credentials.static-provider.secret-access-key",
          "test", "OTEL_EXPORTER_OTLP_ENDPOINT", server,
          "quarkus.otel.bsp.schedule.delay", "100ms");
    }
  }

  /**
   * Um DynamoDB que aceita tudo e guarda a última transação, e um Collector no
   * mesmo endereço que não responde.
   *
   * <p>
   * WHY: o perfil e a classe de teste são carregados por class loaders
   * diferentes; o teste lê a transação pela rota {@code /last-write}.
   */
  static final class FakeAws {

    private final List<String> writes = new CopyOnWriteArrayList<>();

    static String serve() {
      FakeAws aws = new FakeAws();
      try {
        HttpServer server = HttpServer.create(
            new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", aws::answerDynamo);
        server.createContext("/last-write", aws::tellTheLastWrite);
        server.createContext("/v1/traces", aws::holdTheExport);
        server.start();
        return "http://localhost:" + server.getAddress().getPort();
      } catch (IOException failure) {
        throw new UncheckedIOException(failure);
      }
    }

    private void answerDynamo(HttpExchange exchange) throws IOException {
      String body = new String(exchange.getRequestBody().readAllBytes(),
          StandardCharsets.UTF_8);
      if (exchange.getRequestHeaders().getFirst("X-Amz-Target")
          .endsWith("TransactWriteItems")) {
        writes.add(body);
      }
      answer(exchange, "{}");
    }

    private void tellTheLastWrite(HttpExchange exchange) throws IOException {
      answer(exchange, writes.getLast());
    }

    private void holdTheExport(HttpExchange exchange) throws IOException {
      exchange.getRequestBody().readAllBytes();
    }

    private static void answer(HttpExchange exchange, String text)
        throws IOException {
      byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type",
          "application/x-amz-json-1.0");
      exchange.sendResponseHeaders(200, bytes.length);
      exchange.getResponseBody().write(bytes);
      exchange.close();
    }
  }
}
