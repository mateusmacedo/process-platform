package dev.processplatform.board.consumer.adapters.in.queue;

import dev.processplatform.board.core.application.service.NoWorkspaceDeleted;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.AutomationRunsStub;
import dev.processplatform.board.consumer.ShutDownStub;
import dev.processplatform.board.core.application.service.ActivateBinding;
import dev.processplatform.board.core.application.service.AddColumn;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.CreateBoard;
import dev.processplatform.board.core.application.service.CreateCard;
import dev.processplatform.board.core.application.service.CreateCardForEventStart;
import dev.processplatform.board.core.application.service.CreateCardFromIntegration;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.MoveCard;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.application.service.RunStarts;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.PublishedVersion;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceGrants;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.ProcessVersions;
import dev.processplatform.board.persistence.CommandRecords;
import dev.processplatform.board.persistence.DynamoBindings;
import dev.processplatform.board.persistence.DynamoBoards;
import dev.processplatform.board.persistence.DynamoCapacityWaits;
import dev.processplatform.board.persistence.DynamoCardTypes;
import dev.processplatform.board.persistence.DynamoCards;
import dev.processplatform.board.persistence.DynamoColumns;
import dev.processplatform.board.persistence.DynamoReceipts;
import dev.processplatform.board.persistence.TableName;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;

/**
 * A função {@code commands} contra a tabela
 * {@code process-platform-local-board} do Floci, sem implantar nada: o vínculo,
 * o cartão e o movimento que reserva a execução gravam pelos comandos do
 * núcleo, e o lote da {@code board-inbox} chega ao handler montado como na
 * aplicação, com o evento do barramento no corpo de cada mensagem. Cada teste
 * usa um workspace novo, apagado no fim.
 *
 * <p>
 * WHY: o lote é montado aqui, no formato que a fila entrega, em vez de lido
 * da {@code board-inbox}: com a função {@code commands} implantada no Floci, a
 * mensagem publicada seria consumida por ela antes do teste, e a entrega pelo
 * barramento já foi provada no 03.3. Um JUnit sem {@code @QuarkusTest}, como
 * os testes do stream, porque o consumidor só tem o runtime da Lambda.
 */
@Tag("floci")
class FlociCommandsTest {

  private static final String TABLE = "process-platform-local-board";
  private static final String APPLIED = "card.milestone-applied.v1";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final PersonId ANA = new PersonId("p-floci-ana");
  private static final StaticCredentialsProvider FAKE = StaticCredentialsProvider
      .create(AwsBasicCredentials.create("test", "test"));

  private final ClientOverrideConfiguration patience = ClientOverrideConfiguration
      .builder().apiCallAttemptTimeout(Duration.ofSeconds(30))
      .apiCallTimeout(PATIENCE).build();
  private final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE).overrideConfiguration(patience).build();
  private final SqsAsyncClient sqs = SqsAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(FAKE).overrideConfiguration(patience).build();
  private final Clock clock = Clock.systemUTC();
  private final TableName table = new TableName(TABLE);
  private final CommandRecords records = new CommandRecords(dynamo, table,
      new DynamoReceipts(dynamo, table, clock), clock);
  private final DynamoDbEnhancedAsyncClient enhanced = DynamoDbEnhancedAsyncClient
      .builder().dynamoDbClient(dynamo).build();
  private final DynamoBoards boards = new DynamoBoards(enhanced, table,
      records);
  private final DynamoColumns columns = new DynamoColumns(enhanced, table,
      records);
  private final DynamoCards cards = new DynamoCards(enhanced, table, records);
  private final DynamoCardTypes cardTypes = new DynamoCardTypes(enhanced,
      table, records);
  private final DynamoBindings bindings = new DynamoBindings(enhanced, table,
      records);
  private final DynamoCapacityWaits waits = new DynamoCapacityWaits(dynamo,
      enhanced, table, records);
  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final Grants grants = requested -> Uni.createFrom()
      .item(new WorkspaceGrants(requested, ANA, Set.of(BoardPermission.CREATE,
          BoardPermission.UPDATE, BoardPermission.READ)));
  private final ProcessVersions published = (requested, ref) -> Uni
      .createFrom()
      .item(new PublishedVersion(ref, true, Set.of("Em análise"), List.of()));
  private final InboxCommands inbox = inboxWithCardCreation();
  private final CommandsHandler handler = new CommandsHandler(JSON, inbox);

  private InboxCommands inboxWithCardCreation() {
    return new InboxCommands(
        new ApplyMilestone(boards, columns, cards, bindings, waits,
            Duration.ofHours(24), clock),
        new CloseCardRun(cards, waits, clock),
        new ReleaseDelegatedSteps(cards, clock),
        new FinishDelegatedCard(boards, columns, cards, clock),
        AutomationRunsStub.none(),
        new CardCreations(new CreateCardFromIntegration(
            new CreateCard(grants, boards, columns, cards,
                new RunStarts(bindings,
                    () -> new RunId("run-" + UUID.randomUUID())),
                () -> new CardId("card-" + UUID.randomUUID()), clock),
            NoWorkspaceDeleted.check()),
            mock(CreateCardForEventStart.class)),
        null, ShutDownStub.none());
  }

  /** O quadro com "A fazer", "Em revisão" (o gatilho) e "Em análise". */
  private record Contracts(BoardId board, ColumnId todo, ColumnId review,
      ColumnId analysis) {
  }

  @AfterEach
  void removeTheWorkspace() {
    for (Map<String, AttributeValue> item : scan("begins_with(pk, :ws)",
        Map.of(":ws", AttributeValue.fromS("WS#" + workspace.value() + "#")),
        Map.of())) {
      awaited(dynamo.deleteItem(request -> request.tableName(TABLE)
          .key(Map.of("pk", item.get("pk"), "sk", item.get("sk")))));
    }
  }

  @Test
  void movesTheCardToTheMilestoneColumnOnceEvenWithTheMessageRepeated()
      throws IOException {
    Contracts contracts = contracts();
    CardId card = runningCard(contracts);
    String eventId = UUID.randomUUID().toString();
    ObjectNode request = message("card.milestone-requested.v1", eventId,
        JSON.createObjectNode().put("runId", runOf(card)).put("cardId",
            card.value()).put("boardId", contracts.board().value())
            .put("milestone", "Em análise"));

    assertEquals(0, failures(handle(request)));
    assertEquals(0, failures(handle(request)));

    assertEquals(contracts.analysis(), stored(card).column());
    List<Map<String, AttributeValue>> answers = answersTo(card);
    assertEquals(1, answers.size());
    assertEquals(eventId, answers.get(0).get("causationId").s());
    JsonNode body = JSON.readTree(answers.get(0).get("body").s());
    assertEquals("applied", body.path("result").asText());
    assertEquals(contracts.analysis().value(),
        body.path("columnId").asText());
  }

  /**
   * O reprocessamento da DLQ pelo redrive nativo do SQS
   * ({@code StartMessageMoveTask}): a mensagem volta com o mesmo corpo e o
   * mesmo {@code eventId}, o recibo descarta a segunda aplicação, e o recibo
   * dura mais que a DLQ guarda. As filas do teste são temporárias, para a
   * função {@code commands} implantada não consumir a mensagem antes.
   */
  @Test
  void appliesTheMilestoneOnceWhenTheMessageComesBackFromTheDlq()
      throws IOException {
    Contracts contracts = contracts();
    CardId card = runningCard(contracts);
    String eventId = UUID.randomUUID().toString();
    ObjectNode request = message("card.milestone-requested.v1", eventId,
        JSON.createObjectNode().put("runId", runOf(card)).put("cardId",
            card.value()).put("boardId", contracts.board().value())
            .put("milestone", "Em análise"));
    assertEquals(0, failures(handle(request)));
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    String dlqUrl = awaited(sqs.createQueue(create -> create
        .queueName("redrive-dlq-" + suffix))).queueUrl();
    String dlqArn = arnOf(dlqUrl);
    String inboxUrl = awaited(sqs.createQueue(create -> create
        .queueName("redrive-inbox-" + suffix).attributes(Map.of(
            QueueAttributeName.REDRIVE_POLICY,
            "{\"deadLetterTargetArn\":\"" + dlqArn
                + "\",\"maxReceiveCount\":\"5\"}"))))
        .queueUrl();
    try {
      awaited(sqs.sendMessage(send -> send.queueUrl(dlqUrl)
          .messageBody(request.toString())));

      awaited(sqs.startMessageMoveTask(move -> move.sourceArn(dlqArn)
          .destinationArn(arnOf(inboxUrl))));
      Message redriven = receivedFrom(inboxUrl);
      JsonNode event = JSON.readTree(redriven.body());

      assertEquals(eventId, event.path("detail").path("eventId").asText());
      assertEquals(0, failures(handle((ObjectNode) event)));
      assertEquals(contracts.analysis(), stored(card).column());
      assertEquals(1, answersTo(card).size());
      assertTrue(receiptExpiry(eventId).isAfter(
          Instant.now().plus(Duration.ofDays(22))));
    } finally {
      awaited(sqs.deleteQueue(delete -> delete.queueUrl(inboxUrl)));
      awaited(sqs.deleteQueue(delete -> delete.queueUrl(dlqUrl)));
    }
  }

  private String arnOf(String queueUrl) {
    return awaited(sqs.getQueueAttributes(read -> read.queueUrl(queueUrl)
        .attributeNames(QueueAttributeName.QUEUE_ARN))).attributes()
        .get(QueueAttributeName.QUEUE_ARN);
  }

  /** A mensagem que o redrive levou para a fila, com até 30 s de espera. */
  private Message receivedFrom(String queueUrl) {
    Instant giveUp = Instant.now().plus(Duration.ofSeconds(30));
    while (Instant.now().isBefore(giveUp)) {
      List<Message> received = awaited(sqs.receiveMessage(receive -> receive
          .queueUrl(queueUrl).waitTimeSeconds(5).maxNumberOfMessages(1)))
          .messages();
      if (!received.isEmpty()) {
        return received.get(0);
      }
    }
    throw new AssertionError("o redrive não levou a mensagem para a fila");
  }

  private Instant receiptExpiry(String eventId) {
    Map<String, AttributeValue> receipt = awaited(dynamo.getItem(read -> read
        .tableName(TABLE).consistentRead(true).key(Map.of("pk",
            AttributeValue.fromS("WS#" + workspace.value()
                + "#IDEMPOTENCY#system#" + eventId),
            "sk", AttributeValue.fromS("RECEIPT")))))
        .item();
    return Instant.ofEpochSecond(Long.parseLong(receipt.get("expiresAt").n()));
  }

  @Test
  void releasesTheReservationWhenTheRunCloses() throws IOException {
    Contracts contracts = contracts();
    CardId card = runningCard(contracts);
    ObjectNode closed = message("run.closed.v1", UUID.randomUUID().toString(),
        JSON.createObjectNode().put("runId", runOf(card)).put("cardId",
            card.value()).put("boardId", contracts.board().value())
            .put("cause", "cancelled"));

    assertEquals(0, failures(handle(closed)));

    assertEquals(Optional.empty(), stored(card).run());
  }

  private Contracts contracts() {
    Board board = awaited(new CreateBoard(grants, boards,
        () -> new BoardId("b-" + UUID.randomUUID()), clock)
        .execute(new CreateBoard.Command(workspace, "Contratos",
            CodePrefix.standard(), request())));
    AddColumn addColumn = new AddColumn(grants, boards, columns,
        () -> new ColumnId("c-" + UUID.randomUUID()), clock);
    ColumnId todo = column(addColumn, board, "A fazer");
    ColumnId review = column(addColumn, board, "Em revisão");
    ColumnId analysis = column(addColumn, board, "Em análise");
    BindingTerms terms = new BindingTerms(
        new BindingTrigger.ByColumn(review, CardTypeMatch.any()),
        new ProcessVersionRef("proc-floci", 1),
        List.of(new MilestoneColumn("Em análise", analysis)), List.of(),
        ManualColumnChanges.ALLOWED);
    awaited(new ActivateBinding(grants, new ActivateBinding.Reads(boards,
        columns, cardTypes, bindings, published), clock)
        .execute(new ActivateBinding.Command(workspace, board.id(),
            new BindingKey("contract-review"), terms, Optional.empty(),
            request())));
    return new Contracts(board.id(), todo, review, analysis);
  }

  private ColumnId column(AddColumn addColumn, Board board, String name) {
    return awaited(addColumn.execute(
        new AddColumn.Command(workspace, board.id(), name, request()))).id();
  }

  @Test
  void createsTheCardOnceWhenTheSameIntegrationRequestComesTwice()
      throws IOException {
    Contracts contracts = contracts();
    long before = nextNumberOf(contracts.board());
    ObjectNode body = createBody(contracts, "pedido-" + UUID.randomUUID());

    assertEquals(0, failures(handle(createMessage(body))));
    assertEquals(0, failures(handle(createMessage(body))));

    assertEquals(before + 1, nextNumberOf(contracts.board()));
  }

  @Test
  void recognisesACreateRequestToAColumnThatIsNotOnTheBoard()
      throws IOException {
    Contracts contracts = contracts();
    long before = nextNumberOf(contracts.board());
    ObjectNode body = createBody(contracts, "pedido-" + UUID.randomUUID());
    body.put("columnId", "c-inexistente");

    assertEquals(0, failures(handle(createMessage(body))));

    assertEquals(before, nextNumberOf(contracts.board()));
  }

  private long nextNumberOf(BoardId board) {
    return awaited(boards.find(workspace, board)).nextNumber();
  }

  private ObjectNode createBody(Contracts contracts, String senderKey) {
    return JSON.createObjectNode().put("workspaceId", workspace.value())
        .put("integrationId", "int-floci").put("integrationName",
            "Formulário do site")
        .put("senderKey", senderKey)
        .put("boardId", contracts.board().value())
        .put("columnId", contracts.todo().value())
        .put("title", "Novo contato").put("description", "Site");
  }

  /** O pedido da integração com um eventId novo, como uma nova entrega. */
  private ObjectNode createMessage(ObjectNode body) {
    return message(InboxCommands.CARD_CREATE_REQUESTED,
        UUID.randomUUID().toString(), body);
  }

  /** O cartão criado em "A fazer" e levado ao gatilho, com a execução. */
  private CardId runningCard(Contracts contracts) {
    CardId card = awaited(new CreateCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        () -> new CardId("card-" + UUID.randomUUID()), clock)
        .execute(new CreateCard.Command(workspace, contracts.board(),
            contracts.todo(), "Contrato de locação", "", request())))
        .card().id();
    awaited(new MoveCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        (anyWorkspace, anyTask) -> Uni.createFrom().nullItem(), clock)
        .execute(new MoveCard.Command(workspace, card, contracts.review(),
            Optional.empty(), Optional.empty(), request())));
    return card;
  }

  private Card stored(CardId card) {
    return awaited(cards.find(workspace, card));
  }

  private String runOf(CardId card) {
    return stored(card).run().orElseThrow().run().value();
  }

  private static CommandRequest request() {
    String key = UUID.randomUUID().toString();
    return new CommandRequest(new IdempotencyKey(key), "hash-" + key,
        "floci-" + key);
  }

  /** O evento do barramento, como a regra o entrega na fila de entrada. */
  private ObjectNode message(String type, String eventId, ObjectNode body) {
    ObjectNode event = JSON.createObjectNode();
    event.put("version", "0");
    event.put("id", UUID.randomUUID().toString());
    event.put("detail-type", type);
    event.put("source", "dev.processplatform.run");
    ObjectNode detail = event.putObject("detail");
    detail.put("eventId", eventId);
    detail.put("type", type);
    detail.put("workspaceId", workspace.value());
    detail.put("aggregateId", body.path("runId").asText());
    detail.put("aggregateVersion", 3);
    detail.put("actor", "system");
    detail.put("correlationId", "floci-correlation");
    detail.put("causationId", UUID.randomUUID().toString());
    detail.put("origin", "run");
    detail.put("occurredAt", clock.instant().toString());
    detail.set("body", body);
    return event;
  }

  private JsonNode handle(ObjectNode event) throws IOException {
    ObjectNode batch = JSON.createObjectNode();
    batch.putArray("Records").addObject()
        .put("messageId", UUID.randomUUID().toString())
        .put("body", event.toString());
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        JSON.writeValueAsBytes(batch)), output, null);
    return JSON.readTree(output.toString(StandardCharsets.UTF_8));
  }

  private static int failures(JsonNode response) {
    return response.path("batchItemFailures").size();
  }

  /** As respostas ao pedido de marco do cartão, na outbox. */
  private List<Map<String, AttributeValue>> answersTo(CardId card) {
    return scan(
        "begins_with(pk, :outbox) AND #type = :applied AND aggregateId = :card",
        Map.of(":outbox",
            AttributeValue.fromS("WS#" + workspace.value() + "#OUTBOX#"),
            ":applied", AttributeValue.fromS(APPLIED), ":card",
            AttributeValue.fromS(card.value())),
        Map.of("#type", "type"));
  }

  private List<Map<String, AttributeValue>> scan(String filter,
      Map<String, AttributeValue> values, Map<String, String> names) {
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    Map<String, AttributeValue> start = null;
    do {
      ScanRequest.Builder request = ScanRequest.builder().tableName(TABLE)
          .filterExpression(filter).expressionAttributeValues(values)
          .consistentRead(true);
      if (!names.isEmpty()) {
        request.expressionAttributeNames(names);
      }
      if (start != null) {
        request.exclusiveStartKey(start);
      }
      var page = awaited(dynamo.scan(request.build()));
      items.addAll(page.items());
      start = page.hasLastEvaluatedKey() ? page.lastEvaluatedKey() : null;
    } while (start != null);
    return items;
  }

  private static <T> T awaited(Uni<T> pending) {
    return pending.await().atMost(PATIENCE);
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }
}
