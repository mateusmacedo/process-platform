package dev.processplatform.board.consumer.adapters.in.stream;

import dev.processplatform.board.core.application.service.NoWorkspaceDeleted;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.application.service.AddColumn;
import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.AdmitWaitingOccurrences;
import dev.processplatform.board.core.application.service.CreateBoard;
import dev.processplatform.board.core.application.service.OccurrencePorts;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingOccurrences;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.EventOccurrence;
import dev.processplatform.board.core.domain.model.EventStartRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.OccurrenceWait;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunStartPoint;
import dev.processplatform.board.core.domain.model.WorkspaceGrants;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import dev.processplatform.board.persistence.CommandRecords;
import dev.processplatform.board.persistence.DynamoBindings;
import dev.processplatform.board.persistence.DynamoBoards;
import dev.processplatform.board.persistence.DynamoCapacityWaits;
import dev.processplatform.board.persistence.DynamoCards;
import dev.processplatform.board.persistence.DynamoColumns;
import dev.processplatform.board.persistence.DynamoReceipts;
import dev.processplatform.board.persistence.DynamoStartOccurrences;
import dev.processplatform.board.persistence.TableName;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;

/**
 * A fila das ocorrências na tabela do Floci: a que espera, a repetição que o
 * recibo descarta, a leitura pelo índice e a recusa contada no vínculo.
 *
 * <p>
 * WHY: a ocorrência é de um vínculo que o quadro não tem, para a admissão
 * recusá-la. Se ela virasse cartão, o pedido de início publicado abriria no
 * {@code run} implantado uma execução de um processo inexistente.
 */
@Tag("floci")
class FlociWaitingOccurrencesTest {

  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final String TABLE = "process-platform-local-board";
  private static final BindingKey BINDING = new BindingKey("purchases");

  private final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(StaticCredentialsProvider
          .create(AwsBasicCredentials.create("test", "test")))
      .build();
  private final DynamoDbEnhancedAsyncClient enhanced = DynamoDbEnhancedAsyncClient
      .builder().dynamoDbClient(dynamo).build();
  private final Clock clock = Clock.systemUTC();
  private final TableName table = new TableName(TABLE);
  private final CommandRecords records = new CommandRecords(dynamo, table,
      new DynamoReceipts(dynamo, table, clock), clock);
  private final DynamoBoards boards = new DynamoBoards(enhanced, table,
      records);
  private final DynamoColumns columns = new DynamoColumns(enhanced, table,
      records);
  private final DynamoStartOccurrences occurrences = new DynamoStartOccurrences(
      dynamo, enhanced, table, records);
  private final AdmitWaitingOccurrences admit = new AdmitWaitingOccurrences(
      new OccurrencePorts(boards, columns,
          new DynamoCards(enhanced, table, records),
          new DynamoBindings(enhanced, table, records),
          new DynamoCapacityWaits(dynamo, enhanced, table, records),
          occurrences, NoWorkspaceDeleted.check()),
      () -> new CardId("card-" + UUID.randomUUID()), clock,
      (unreadable, cause) -> {
      });
  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final Grants grants = requested -> Uni.createFrom()
      .item(new WorkspaceGrants(requested, new PersonId("p-floci-ana"),
          Set.of(BoardPermission.CREATE, BoardPermission.UPDATE,
              BoardPermission.READ)));

  @AfterEach
  void removeTheWorkspace() {
    ScanRequest request = ScanRequest.builder().tableName(TABLE)
        .filterExpression("begins_with(pk, :ws)")
        .expressionAttributeValues(Map.of(":ws",
            AttributeValue.fromS("WS#" + workspace.value() + "#")))
        .consistentRead(true).build();
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    awaited(Uni.createFrom().completionStage(dynamo.scanPaginator(request)
        .subscribe(page -> items.addAll(page.items()))));
    for (Map<String, AttributeValue> item : items) {
      awaited(Uni.createFrom()
          .completionStage(dynamo.deleteItem(delete -> delete.tableName(TABLE)
              .key(Map.of("pk", item.get("pk"), "sk", item.get("sk"))))));
    }
  }

  @Test
  void keepsTheOccurrenceOnceAndCountsItsRefusalInTheBinding() {
    Column birth = birthColumn();
    OccurrenceWait wait = waitingFor(birth);

    assertTrue(awaited(hold(wait, birth)).booleanValue());
    assertFalse(awaited(hold(wait, birth)).booleanValue());

    assertEquals(wait, awaited(
        occurrences.oldest(workspace, birth.board(), birth.id())));
    assertTrue(awaited(occurrences.all())
        .contains(new StartOccurrences.Queued(workspace, wait)));
    assertEquals(new BindingOccurrences(1, List.of()), shown(birth));

    awaited(admit.execute(AdmitCapacityWaits.Command.inBoard(workspace,
        birth.board(), birth.id())));

    assertNull(awaited(
        occurrences.oldest(workspace, birth.board(), birth.id())));
    BindingOccurrences after = shown(birth);
    assertEquals(0, after.waiting());
    assertEquals(1, after.refused().size());
    assertEquals("binding_removed", after.refused().get(0).code());
    assertEquals(1, after.refused().get(0).count());
  }

  private Column birthColumn() {
    Board board = awaited(new CreateBoard(grants, boards,
        () -> new BoardId("b-" + UUID.randomUUID()), clock)
        .execute(new CreateBoard.Command(workspace, "Compras",
            CodePrefix.standard(), request())));
    return awaited(new AddColumn(grants, boards, columns,
        () -> new ColumnId("c-" + UUID.randomUUID()), clock)
        .execute(new AddColumn.Command(workspace, board.id(), "Pedidos",
            request())));
  }

  private OccurrenceWait waitingFor(Column birth) {
    RunStartPoint start = RunStartPoint.byEvent("order",
        ProcessStart.Kind.MESSAGE, "def-order",
        Map.of("cliente", "Ana", "itens", 3));
    EventStartRequest request = new EventStartRequest(birth.board(), BINDING,
        1, new RunId("run-" + UUID.randomUUID()), "Compras: Pedido chegou",
        new EventOccurrence(birth.board().value() + "/purchases/order/1",
            start));
    return new OccurrenceWait(request, birth.id(), clock.instant(),
        new Causation("evt-floci", "correlation-floci"), ChainLink.person());
  }

  private Uni<Boolean> hold(OccurrenceWait wait, Column birth) {
    String key = "event-start:" + wait.request().occurrence().digest();
    return occurrences.hold(workspace, wait, birth,
        new CommandContext(Actor.system(), new IdempotencyKey(key), key,
            wait.cause().correlationId(), wait.cause().causationId(),
            wait.chain()));
  }

  private BindingOccurrences shown(Column birth) {
    return awaited(occurrences.of(workspace, birth.board())).get(BINDING);
  }

  private static CommandRequest request() {
    String key = UUID.randomUUID().toString();
    return new CommandRequest(new IdempotencyKey(key), "hash-" + key,
        "floci-" + key);
  }

  private static <T> T awaited(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }
}
