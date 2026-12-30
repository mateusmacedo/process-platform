package dev.processplatform.board.consumer.adapters.in.stream;

import dev.processplatform.board.core.application.service.NoWorkspaceDeleted;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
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
import dev.processplatform.board.consumer.WaitingOccurrencesStub;
import dev.processplatform.board.consumer.adapters.in.queue.CommandsHandler;
import dev.processplatform.board.consumer.adapters.in.queue.InboxCommands;
import dev.processplatform.board.core.application.service.ActivateBinding;
import dev.processplatform.board.core.application.service.AddColumn;
import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.ColumnTarget;
import dev.processplatform.board.core.application.service.CreateBoard;
import dev.processplatform.board.core.application.service.CreateCard;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.MoveCard;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.application.service.RunStarts;
import dev.processplatform.board.core.application.service.SetWipLimit;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardRunning;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.PublishedVersion;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunTrigger;
import dev.processplatform.board.core.domain.model.WipLimit;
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
import dev.processplatform.outbox.StreamRecord;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;

/**
 * A espera por vaga contra a tabela {@code process-platform-local-board} do
 * Floci (ADR 0042), sem implantar nada: a coluna do marco com limite rígido
 * cheio recebe três pedidos de marco pela função {@code commands}, que viram
 * três esperas; dois cartões saem dela ao mesmo tempo, e as admissões dos dois
 * {@code card.moved.v1}, lidos da outbox e entregues como registros do stream,
 * rodam em paralelo. Cada teste usa um workspace novo, apagado no fim.
 *
 * <p>
 * WHY: os registros do stream são montados com os itens da outbox, e não
 * lidos do stream, para as duas admissões começarem juntas; a leitura do
 * stream já é provada pelo {@code FlociParentFollowsChildrenTest}. Um JUnit sem
 * {@code @QuarkusTest}, porque o consumidor só tem o runtime da Lambda.
 */
@Tag("floci")
class FlociCapacityTest {

  private static final String TABLE = "process-platform-local-board";
  private static final String APPLIED = "card.milestone-applied.v1";
  private static final String MOVED = "card.moved.v1";
  private static final String REVIEWING = "Em análise";
  private static final BindingKey BINDING = new BindingKey("contract-review");
  private static final int LIMIT = 2;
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
      .item(new PublishedVersion(ref, true, Set.of(REVIEWING), List.of()));
  private final CommandsHandler commands = new CommandsHandler(JSON,
      new InboxCommands(
          new ApplyMilestone(boards, columns, cards, bindings, waits,
              Duration.ofHours(24), clock),
          new CloseCardRun(cards, waits, clock),
          new ReleaseDelegatedSteps(cards, clock),
          new FinishDelegatedCard(boards, columns, cards, clock),
          AutomationRunsStub.none(), null, null, ShutDownStub.none()));
  private final OutboxFacts stream = new OutboxFacts(
      new AdmitCapacityWaits(boards, columns, cards, waits, clock,
          NoWorkspaceDeleted.check()),
      WaitingOccurrencesStub.none(), AutomationRunsStub.none(), JSON);

  /**
   * O quadro com "A fazer", "Em revisão" (o gatilho), "Em análise" (o marco,
   * com limite rígido cheio pelos dois ocupantes) e "Saída".
   */
  private record Contracts(BoardId board, ColumnId todo, ColumnId review,
      ColumnId analysis, ColumnId exit, List<CardId> occupants) {
  }

  /** O cartão em execução e o {@code eventId} do pedido de marco dele. */
  private record Request(CardId card, String eventId) {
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
  void twoSlotsOpenedTogetherAdmitTheTwoOldestWaitsOnceEach()
      throws IOException {
    Contracts contracts = contracts();
    List<Request> requests = new ArrayList<>();
    for (int count = 0; count < 3; count++) {
      requests.add(requestMilestone(contracts, runningCard(contracts)));
    }
    for (Request request : requests) {
      assertEquals(CapacityWait.State.WAITING,
          stored(request.card()).capacityWait().orElseThrow().state());
      assertTrue(answersTo(request.card()).isEmpty());
    }
    long revisionBefore = column(contracts, contracts.analysis()).revision()
        .value();
    leaveTogether(contracts);
    List<StreamRecord> departures = departuresFrom(contracts);

    admitTogether(departures);
    admitTogether(departures);

    for (Request request : requests.subList(0, 2)) {
      assertAdmittedOnce(contracts, request);
    }
    Request last = requests.get(2);
    assertEquals(contracts.todo(), stored(last.card()).column());
    assertEquals(CapacityWait.State.WAITING,
        stored(last.card()).capacityWait().orElseThrow().state());
    assertTrue(answersTo(last.card()).isEmpty());
    assertEquals(last.card(), awaited(
        waits.oldest(workspace, contracts.board(), contracts.analysis()))
        .card());
    Column analysis = column(contracts, contracts.analysis());
    assertEquals(LIMIT, analysis.occupancy());
    assertEquals(revisionBefore + contracts.occupants().size() + LIMIT,
        analysis.revision().value());
    assertEquals(LIMIT, liveCardsIn(contracts.analysis()));
  }

  @Test
  void aSecondRequestForTheColumnJoinsTheWaitAndEachAnswerKeepsItsCause()
      throws IOException {
    Contracts contracts = contracts();
    CardId card = runningCard(contracts);
    Request first = requestMilestone(contracts, card, "floci-branch-a");
    Request second = requestMilestone(contracts, card, "floci-branch-b");
    CapacityWait joined = stored(card).capacityWait().orElseThrow();
    assertEquals(List.of(first.eventId(), second.eventId()),
        joined.requests().stream().map(asked -> asked.eventId().value())
            .toList());
    assertEquals(joined, awaited(
        waits.oldest(workspace, contracts.board(), contracts.analysis())));
    assertTrue(answersTo(card).isEmpty());
    leaveTogether(contracts);

    admitTogether(departuresFrom(contracts));

    assertEquals(contracts.analysis(), stored(card).column());
    assertEquals(Optional.empty(), stored(card).capacityWait());
    List<Map<String, AttributeValue>> answers = answersTo(card);
    assertEquals(2, answers.size());
    assertEquals(Set.of(first.eventId() + "/floci-branch-a",
        second.eventId() + "/floci-branch-b"), causesOf(answers));
    assertEquals(1, movesInto(card, contracts.analysis()));
  }

  private static Set<String> causesOf(
      List<Map<String, AttributeValue>> answers) {
    Set<String> causes = new HashSet<>();
    for (Map<String, AttributeValue> answer : answers) {
      causes.add(answer.get("causationId").s() + "/"
          + answer.get("correlationId").s());
    }
    return causes;
  }

  private void assertAdmittedOnce(Contracts contracts, Request request)
      throws IOException {
    Card admitted = stored(request.card());
    assertEquals(contracts.analysis(), admitted.column());
    assertEquals(Optional.empty(), admitted.capacityWait());
    List<Map<String, AttributeValue>> answers = answersTo(request.card());
    assertEquals(1, answers.size());
    assertEquals(request.eventId(), answers.get(0).get("causationId").s());
    JsonNode body = JSON.readTree(answers.get(0).get("body").s());
    assertEquals("applied", body.path("result").asText());
    assertEquals(1, movesInto(request.card(), contracts.analysis()));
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
    ColumnId analysis = column(addColumn, board, REVIEWING);
    ColumnId exit = column(addColumn, board, "Saída");
    List<CardId> occupants = List.of(created(board.id(), analysis),
        created(board.id(), analysis));
    awaited(new SetWipLimit(grants, boards, columns, clock)
        .execute(new SetWipLimit.Command(new ColumnTarget(workspace,
            board.id(), analysis, Optional.empty(), request()),
            new WipLimit(LIMIT, true))));
    BindingTerms terms = new BindingTerms(
        new BindingTrigger.ByColumn(review, CardTypeMatch.any()),
        new ProcessVersionRef("proc-floci", 1),
        List.of(new MilestoneColumn(REVIEWING, analysis)), List.of(),
        ManualColumnChanges.ALLOWED, AutomatedMoveAtCapacity.WAIT);
    awaited(new ActivateBinding(grants, new ActivateBinding.Reads(boards,
        columns, cardTypes, bindings, published), clock)
        .execute(new ActivateBinding.Command(workspace, board.id(),
            BINDING, terms, Optional.empty(),
            request())));
    return new Contracts(board.id(), todo, review, analysis, exit,
        occupants);
  }

  private ColumnId column(AddColumn addColumn, Board board, String name) {
    return awaited(addColumn.execute(
        new AddColumn.Command(workspace, board.id(), name, request()))).id();
  }

  private CardId created(BoardId board, ColumnId column) {
    return awaited(createCard().execute(new CreateCard.Command(workspace,
        board, column, "Ocupante", "", request()))).card().id();
  }

  private CreateCard createCard() {
    return new CreateCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        () -> new CardId("card-" + UUID.randomUUID()), clock);
  }

  private MoveCard moveCard() {
    return new MoveCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        (anyWorkspace, anyTask) -> Uni.createFrom().nullItem(), clock);
  }

  /**
   * O cartão criado em "A fazer" com a execução reservada pela versão do
   * vínculo, sem o pedido de início.
   *
   * <p>
   * WHY: com o {@code run} implantado no Floci, o pedido de início publicado
   * abriria uma execução de verdade do processo inexistente, que acabaria e
   * mandaria o {@code run.closed.v1}; o {@code board-consumer} implantado
   * soltaria a reserva e a espera no meio do teste.
   */
  private CardId runningCard(Contracts contracts) {
    CardId card = awaited(createCard().execute(new CreateCard.Command(
        workspace, contracts.board(), contracts.todo(), "Contrato", "",
        request()))).card().id();
    BoardBindingVersion binding = awaited(
        bindings.head(workspace, contracts.board(), BINDING));
    CommandContext context = request().by(Actor.of(ANA));
    Card reserved = CardRunning.reserve(stored(card),
        new CardRunning.Start(new RunId("run-" + UUID.randomUUID()), binding,
            RunTrigger.COLUMN),
        context, new Authorship(workspace, context.actor(), clock.instant()))
        .state();
    awaited(cards.save(workspace, new Change<>(reserved, List.of()),
        context));
    return card;
  }

  /** O pedido do marco da coluna cheia, pela função {@code commands}. */
  private Request requestMilestone(Contracts contracts, CardId card)
      throws IOException {
    return requestMilestone(contracts, card, "floci-correlation");
  }

  private Request requestMilestone(Contracts contracts, CardId card,
      String correlation) throws IOException {
    String eventId = UUID.randomUUID().toString();
    ObjectNode requested = message(eventId, correlation, JSON.createObjectNode()
        .put("runId", stored(card).run().orElseThrow().run().value())
        .put("cardId", card.value())
        .put("boardId", contracts.board().value())
        .put("milestone", REVIEWING));
    assertEquals(0, failures(handle(requested)));
    return new Request(card, eventId);
  }

  /** Os dois ocupantes saem para "Saída" ao mesmo tempo. */
  private void leaveTogether(Contracts contracts) {
    List<Uni<?>> departures = new ArrayList<>();
    for (CardId occupant : contracts.occupants()) {
      departures.add(moveCard().execute(new MoveCard.Command(workspace,
          occupant, contracts.exit(), Optional.empty(), Optional.empty(),
          request())));
    }
    awaited(Uni.combine().all().unis(departures).discardItems());
  }

  /** Os {@code card.moved.v1} das saídas, como o stream os entrega. */
  private List<StreamRecord> departuresFrom(Contracts contracts) {
    List<StreamRecord> departures = new ArrayList<>();
    for (CardId occupant : contracts.occupants()) {
      List<Map<String, AttributeValue>> moved = factsOf(MOVED, occupant);
      assertEquals(1, moved.size());
      departures.add(new StreamRecord(UUID.randomUUID().toString(), "INSERT",
          image(moved.get(0))));
    }
    return departures;
  }

  /** As admissões dos registros ao mesmo tempo, como dois lotes do stream. */
  private void admitTogether(List<StreamRecord> departures) {
    List<Uni<Void>> admissions = new ArrayList<>();
    for (StreamRecord departure : departures) {
      admissions.add(stream.apply(departure));
    }
    awaited(Uni.combine().all().unis(admissions).discardItems());
  }

  private Card stored(CardId card) {
    return awaited(cards.find(workspace, card));
  }

  private Column column(Contracts contracts, ColumnId id) {
    return awaited(columns.of(workspace, contracts.board())).stream()
        .filter(found -> found.id().equals(id)).findFirst().orElseThrow();
  }

  private long liveCardsIn(ColumnId column) {
    return scan("begins_with(pk, :ws) AND sk = :card AND columnId = :column"
        + " AND attribute_not_exists(archivedAt)",
        Map.of(":ws", AttributeValue.fromS("WS#" + workspace.value() + "#"),
            ":card", AttributeValue.fromS("CARD"), ":column",
            AttributeValue.fromS(column.value())),
        Map.of()).size();
  }

  private long movesInto(CardId card, ColumnId column) throws IOException {
    long count = 0;
    for (Map<String, AttributeValue> fact : factsOf(MOVED, card)) {
      JsonNode body = JSON.readTree(fact.get("body").s());
      if (column.value().equals(body.path("toColumnId").asText())) {
        count++;
      }
    }
    return count;
  }

  private List<Map<String, AttributeValue>> answersTo(CardId card) {
    return factsOf(APPLIED, card);
  }

  /** Os fatos do tipo gravados na outbox para o cartão. */
  private List<Map<String, AttributeValue>> factsOf(String type,
      CardId card) {
    return scan(
        "begins_with(pk, :outbox) AND #type = :type AND aggregateId = :card",
        Map.of(":outbox",
            AttributeValue.fromS("WS#" + workspace.value() + "#OUTBOX#"),
            ":type", AttributeValue.fromS(type), ":card",
            AttributeValue.fromS(card.value())),
        Map.of("#type", "type"));
  }

  private static CommandRequest request() {
    String key = UUID.randomUUID().toString();
    return new CommandRequest(new IdempotencyKey(key), "hash-" + key,
        "floci-" + key);
  }

  /** O pedido de marco do barramento, como a regra o entrega na fila. */
  private ObjectNode message(String eventId, String correlation,
      ObjectNode body) {
    ObjectNode event = JSON.createObjectNode();
    event.put("version", "0");
    event.put("id", UUID.randomUUID().toString());
    event.put("detail-type", "card.milestone-requested.v1");
    event.put("source", "dev.processplatform.run");
    ObjectNode detail = event.putObject("detail");
    detail.put("eventId", eventId);
    detail.put("type", "card.milestone-requested.v1");
    detail.put("workspaceId", workspace.value());
    detail.put("aggregateId", body.path("runId").asText());
    detail.put("aggregateVersion", 3);
    detail.put("actor", "system");
    detail.put("correlationId", correlation);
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
    commands.handleRequest(new ByteArrayInputStream(
        JSON.writeValueAsBytes(batch)), output, null);
    return JSON.readTree(output.toString(StandardCharsets.UTF_8));
  }

  private static int failures(JsonNode response) {
    return response.path("batchItemFailures").size();
  }

  /** O item no formato da imagem do stream ({@code {"S": "..."}}). */
  private static ObjectNode image(Map<String, AttributeValue> item) {
    ObjectNode image = JSON.createObjectNode();
    for (Map.Entry<String, AttributeValue> attribute : item.entrySet()) {
      AttributeValue value = attribute.getValue();
      ObjectNode typed = image.putObject(attribute.getKey());
      if (value.s() != null) {
        typed.put("S", value.s());
      } else if (value.n() != null) {
        typed.put("N", value.n());
      }
    }
    return image;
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
