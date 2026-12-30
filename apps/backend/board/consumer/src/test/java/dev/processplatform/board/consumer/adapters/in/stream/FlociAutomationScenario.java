package dev.processplatform.board.consumer.adapters.in.stream;

import dev.processplatform.board.core.application.service.NoWorkspaceDeleted;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.AfterEach;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.WaitingOccurrencesStub;
import dev.processplatform.board.core.application.service.AddBoardLabel;
import dev.processplatform.board.core.application.service.AddCardLabel;
import dev.processplatform.board.core.application.service.AddColumn;
import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.ArchiveCard;
import dev.processplatform.board.core.application.service.AssignCard;
import dev.processplatform.board.core.application.service.AutomationBoardPorts;
import dev.processplatform.board.core.application.service.AutomationRulePorts;
import dev.processplatform.board.core.application.service.BoardTarget;
import dev.processplatform.board.core.application.service.CardTarget;
import dev.processplatform.board.core.application.service.ChooseDoneColumn;
import dev.processplatform.board.core.application.service.CreateAutomation;
import dev.processplatform.board.core.application.service.CreateBoard;
import dev.processplatform.board.core.application.service.CreateCard;
import dev.processplatform.board.core.application.service.MoveCard;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.application.service.RunStarts;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationTemplate;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WorkspaceGrants;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.model.WorkspaceMember;
import dev.processplatform.board.core.domain.port.out.CardActivities;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.People;
import dev.processplatform.board.persistence.CommandRecords;
import dev.processplatform.board.persistence.DynamoAutomationExecutions;
import dev.processplatform.board.persistence.DynamoAutomations;
import dev.processplatform.board.persistence.DynamoBindings;
import dev.processplatform.board.persistence.DynamoBoards;
import dev.processplatform.board.persistence.DynamoCapacityWaits;
import dev.processplatform.board.persistence.DynamoCardActivities;
import dev.processplatform.board.persistence.DynamoCardTypes;
import dev.processplatform.board.persistence.DynamoCards;
import dev.processplatform.board.persistence.DynamoColumns;
import dev.processplatform.board.persistence.DynamoReceipts;
import dev.processplatform.board.persistence.JsonSchemaCardFieldsValidator;
import dev.processplatform.board.persistence.TableName;
import dev.processplatform.process.cel.CelExpressionEngine;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DescribeTableRequest;
import software.amazon.awssdk.services.dynamodb.model.Record;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.Shard;
import software.amazon.awssdk.services.dynamodb.model.ShardIteratorType;
import software.amazon.awssdk.services.dynamodb.streams.DynamoDbStreamsAsyncClient;

/**
 * A base das integrações das automações com o Floci: o núcleo grava pelos
 * adaptadores de verdade, os registros saem do stream pelo SDK e chegam ao
 * handler da Lambda do consumidor, como na aplicação. Cada teste usa um
 * workspace novo, e o {@code @AfterEach} apaga só os itens dele.
 *
 * <p>
 * WHY: um JUnit sem {@code @QuarkusTest}, pelo mesmo motivo do
 * {@code FlociAutomationsTest}: o consumidor só tem o runtime da Lambda.
 *
 * <p>
 * NOTE: o consumidor não precisa estar implantado para estes testes; o caminho
 * do stream é o handler chamado com os registros lidos do stream real. Os
 * testes que dependem da Lambda implantada ficam atrás de
 * {@code -Pdeployed=true}. Se ela estiver implantada, o gatilho {@code stream}
 * dela fica desligado durante os outros: ela avaliaria os mesmos eventos ao
 * mesmo tempo, e o registro que fica poderia ser o de quem chegou depois.
 */
public abstract class FlociAutomationScenario {

  protected static final String TABLE = "process-platform-local-board";
  protected static final URI FLOCI = URI.create("http://localhost:4566");
  protected static final Duration PATIENCE = Duration.ofSeconds(60);
  protected static final Duration WAIT = Duration.ofSeconds(60);
  protected static final Duration POLL = Duration.ofMillis(500);
  protected static final ObjectMapper JSON = new ObjectMapper();
  protected static final PersonId ANA = new PersonId("p-floci-ana");
  protected static final String CREATED = "card.created.v1";
  protected static final String MOVED = "card.moved.v1";
  protected static final String ARCHIVED = "card.archived.v1";

  private final ClientOverrideConfiguration patience = ClientOverrideConfiguration
      .builder().apiCallAttemptTimeout(Duration.ofSeconds(30))
      .apiCallTimeout(PATIENCE).build();
  protected final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(StaticCredentialsProvider
          .create(AwsBasicCredentials.create("test", "test")))
      .overrideConfiguration(patience).build();
  protected final DynamoDbStreamsAsyncClient streams = DynamoDbStreamsAsyncClient
      .builder().endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(StaticCredentialsProvider
          .create(AwsBasicCredentials.create("test", "test")))
      .overrideConfiguration(patience).build();
  protected final Clock clock = Clock.systemUTC();
  protected final TableName table = new TableName(TABLE);
  protected final CommandRecords records = new CommandRecords(dynamo, table,
      new DynamoReceipts(dynamo, table, clock), clock);
  protected final DynamoDbEnhancedAsyncClient enhanced = DynamoDbEnhancedAsyncClient
      .builder().dynamoDbClient(dynamo).build();
  protected final DynamoBoards boards = new DynamoBoards(enhanced, table,
      records);
  protected final DynamoColumns columns = new DynamoColumns(enhanced, table,
      records);
  protected final DynamoCards cards = new DynamoCards(enhanced, table, records);
  protected final DynamoCardTypes cardTypes = new DynamoCardTypes(enhanced,
      table, records);
  protected final DynamoBindings bindings = new DynamoBindings(enhanced, table,
      records);
  protected final DynamoAutomations automations = new DynamoAutomations(
      enhanced, table, records);
  protected final DynamoAutomationExecutions executions = new DynamoAutomationExecutions(
      dynamo, table, records, clock);
  protected final DynamoCapacityWaits waits = new DynamoCapacityWaits(dynamo,
      enhanced, table, records);
  protected final DynamoCardActivities activities = new DynamoCardActivities(
      enhanced, table);
  protected final CelExpressionEngine engine = new CelExpressionEngine(10_000);
  protected final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  protected final Grants grants = requested -> Uni.createFrom()
      .item(new WorkspaceGrants(requested, ANA, Set.of(BoardPermission.CREATE,
          BoardPermission.UPDATE, BoardPermission.READ,
          BoardPermission.START_EXECUTIONS)));
  protected final People people = (workspaceId, person) -> Uni.createFrom()
      .item(new WorkspaceMember(workspaceId, person, "Ana"));
  protected final RunAutomations runs = new RunAutomations(
      new AutomationBoardPorts(boards, columns, cardTypes, bindings), cards,
      new AutomationRulePorts(automations, engine,
          new JsonSchemaCardFieldsValidator()),
      executions, clock, NoWorkspaceDeleted.check());
  private final StreamHandler handler = new StreamHandler(JSON,
      new OutboxFacts(
          new AdmitCapacityWaits(boards, columns, cards, waits, clock,
              NoWorkspaceDeleted.check()),
          WaitingOccurrencesStub.none(), runs, JSON));
  private BoardId boardId;

  /** Apaga os itens do workspace do teste, como o FlociAutomationsTest. */
  @AfterEach
  protected void removeTheWorkspace() {
    for (Map<String, AttributeValue> item : scan(
        "begins_with(pk, :workspace)", Map.of(":workspace",
            AttributeValue.fromS("WS#" + workspace.value() + "#")))) {
      awaited(dynamo.deleteItem(request -> request.tableName(TABLE)
          .key(Map.of("pk", item.get("pk"), "sk", item.get("sk")))));
    }
  }

  protected final Board board(String name) {
    Board created = awaited(new CreateBoard(grants, boards,
        () -> new BoardId("b-" + UUID.randomUUID()), clock)
        .execute(new CreateBoard.Command(workspace, name, CodePrefix.standard(),
            request())));
    boardId = created.id();
    return created;
  }

  protected final ColumnId column(Board board, String name) {
    return awaited(new AddColumn(grants, boards, columns,
        () -> new ColumnId("c-" + UUID.randomUUID()), clock)
        .execute(new AddColumn.Command(workspace, board.id(), name,
            request())))
        .id();
  }

  /** A coluna de conclusão do quadro, escolhida por uma pessoa. */
  protected final ColumnId doneColumn(Board board, String name) {
    ColumnId done = column(board, name);
    awaited(new ChooseDoneColumn(grants, boards, columns, clock)
        .execute(new ChooseDoneColumn.Command(
            new BoardTarget(workspace, board.id(), Optional.empty(),
                request()),
            done)));
    return done;
  }

  protected final CardId card(Board board, ColumnId column, String title) {
    return card(board, column, title, Optional.empty());
  }

  protected final CardId card(Board board, ColumnId column, String title,
      Optional<CardId> parent) {
    return awaited(new CreateCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        () -> new CardId("card-" + UUID.randomUUID()), clock)
        .execute(new CreateCard.Command(workspace, board.id(), column, title,
            "", parent, request())))
        .card().id();
  }

  protected final void move(CardId card, ColumnId target) {
    awaited(new MoveCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        (anyWorkspace, anyTask) -> Uni.createFrom().nullItem(), clock)
        .execute(new MoveCard.Command(workspace, card, target,
            Optional.empty(), Optional.empty(), request())));
  }

  protected final void archive(CardId card) {
    awaited(new ArchiveCard(grants, boards, columns, cards, clock)
        .execute(new ArchiveCard.Command(cardTarget(card))));
  }

  protected final void assign(CardId card, PersonId person) {
    awaited(new AssignCard(grants, people, boards, cards, clock)
        .execute(new AssignCard.Command(cardTarget(card), person)));
  }

  protected final void label(CardId card, LabelId label) {
    awaited(new AddCardLabel(grants, boards, cards, clock)
        .execute(new AddCardLabel.Command(cardTarget(card), label)));
  }

  protected final LabelId boardLabel(Board board, String name) {
    return awaited(new AddBoardLabel(grants, boards,
        () -> new LabelId("l-" + UUID.randomUUID()), clock)
        .execute(new AddBoardLabel.Command(workspace, board.id(), name,
            Color.INFO, request())))
        .label().id();
  }

  /** Instala no quadro o modelo do catálogo, como a pessoa faz no painel. */
  protected final AutomationId install(Board board, String templateKey) {
    Automation.Definition definition = AutomationTemplate.find(templateKey)
        .orElseThrow().definition();
    return awaited(new CreateAutomation(grants,
        new AutomationBoardPorts(boards, columns, cardTypes, bindings),
        people,
        new AutomationRulePorts(automations, engine,
            new JsonSchemaCardFieldsValidator()),
        () -> new AutomationId("a-" + UUID.randomUUID()), clock)
        .execute(new CreateAutomation.Command(workspace, board.id(), definition,
            request())))
        .id();
  }

  protected final Card stored(CardId card) {
    return awaited(cards.find(workspace, card));
  }

  protected final List<AutomationExecution> runsOf(AutomationId automation,
      String eventId) {
    return runsOf(automation).stream()
        .filter(run -> run.eventId().equals(eventId)).toList();
  }

  protected final List<AutomationExecution> runsOf(AutomationId automation) {
    return awaited(executions.of(workspace, boardId, automation, null, 100))
        .executions();
  }

  /** Quantas linhas da outbox têm essa causa, como as de um efeito. */
  protected final int causedBy(String eventId) {
    return scan("begins_with(pk, :outbox) AND causationId = :cause",
        Map.of(":outbox", AttributeValue.fromS(
            "WS#" + workspace.value() + "#OUTBOX#"), ":cause",
            AttributeValue.fromS(eventId)))
        .size();
  }

  /**
   * Quantos fatos de um tipo o cartão tem na outbox, qualquer que seja a causa.
   */
  protected final int eventsOf(CardId card, String type) {
    int count = 0;
    for (Map<String, AttributeValue> item : scan(
        "begins_with(pk, :outbox) AND aggregateId = :card",
        Map.of(":outbox", AttributeValue.fromS(
            "WS#" + workspace.value() + "#OUTBOX#"), ":card",
            AttributeValue.fromS(card.value())))) {
      if ("EVENT".equals(text(item, "sk")) && type.equals(text(item, "type"))) {
        count++;
      }
    }
    return count;
  }

  /** A atividade do cartão, na ordem em que o quadro a mostra. */
  protected final List<CardActivity> activityOf(CardId card) {
    return awaited(activities.list(workspace,
        new CardActivities.Listing(card, null, 50))).entries();
  }

  /** Verdadeiro quando o cartão tem uma atividade feita pela automação. */
  protected final boolean doneByAutomation(CardId card,
      AutomationId automation) {
    return activityOf(card).stream()
        .anyMatch(entry -> entry.automation()
            .map(link -> link.automationId().equals(automation.value()))
            .orElse(false));
  }

  /** Os iteradores do fim de cada shard aberto, tomados antes da mudança. */
  protected final List<String> latestIterators() {
    String streamArn = awaited(dynamo.describeTable(
        DescribeTableRequest.builder().tableName(TABLE).build())).table()
        .latestStreamArn();
    List<Shard> shards = awaited(streams.describeStream(request -> request
        .streamArn(streamArn))).streamDescription().shards();
    List<String> iterators = new ArrayList<>();
    for (Shard shard : shards) {
      if (shard.sequenceNumberRange().endingSequenceNumber() == null) {
        iterators.add(awaited(streams.getShardIterator(request -> request
            .streamArn(streamArn).shardId(shard.shardId())
            .shardIteratorType(ShardIteratorType.LATEST))).shardIterator());
      }
    }
    return iterators;
  }

  /** Lê os registros novos dos iteradores, que avançam em {@code cursors}. */
  protected final List<Record> pullNew(List<String> cursors) {
    List<Record> delivered = new ArrayList<>();
    for (int index = 0; index < cursors.size(); index++) {
      String iterator = cursors.get(index);
      var page = awaited(streams.getRecords(request -> request
          .shardIterator(iterator)));
      delivered.addAll(page.records());
      if (page.nextShardIterator() != null) {
        cursors.set(index, page.nextShardIterator());
      }
    }
    return delivered;
  }

  /** Lê o stream até chegar o fato do cartão, ou falha no prazo. */
  protected final List<Record> pullUntil(List<String> cursors, String type,
      CardId card) {
    List<Record> delivered = new ArrayList<>();
    long deadline = System.nanoTime() + WAIT.toNanos();
    while (System.nanoTime() < deadline) {
      delivered.addAll(pullNew(cursors));
      if (findEvent(delivered, type, card).isPresent()) {
        return delivered;
      }
      pause();
    }
    throw new AssertionError("o fato " + type + " não chegou ao stream");
  }

  protected static String eventOf(List<Record> delivered, String type,
      CardId card) {
    return findEvent(delivered, type, card).orElseThrow();
  }

  /** Entrega os registros ao handler como a Lambda faria. */
  protected final void handle(List<Record> delivered) throws IOException {
    ObjectNode event = JSON.createObjectNode();
    ArrayNode list = event.putArray("Records");
    for (Record streamRecord : delivered) {
      ObjectNode entry = list.addObject();
      entry.put("eventName", streamRecord.eventNameAsString());
      ObjectNode change = entry.putObject("dynamodb");
      change.put("SequenceNumber", streamRecord.dynamodb().sequenceNumber());
      change.set("NewImage", DynamoJson.of(streamRecord.dynamodb().newImage()));
    }
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        JSON.writeValueAsBytes(event)), output, null);
    JsonNode reply = JSON.readTree(output.toString(StandardCharsets.UTF_8));
    assertEquals(0, reply.path("batchItemFailures").size());
  }

  protected final void pause() {
    Uni.createFrom().voidItem().onItem().delayIt().by(POLL).await()
        .indefinitely();
  }

  protected static CommandRequest request() {
    String key = UUID.randomUUID().toString();
    return new CommandRequest(new IdempotencyKey(key), "hash-" + key,
        "floci-" + key);
  }

  protected static <T> T awaited(CompletableFuture<T> pending) {
    return Uni.createFrom().completionStage(pending).await().atMost(PATIENCE);
  }

  protected static <T> T awaited(Uni<T> uni) {
    return uni.await().atMost(PATIENCE);
  }

  /**
   * WHY: o filtro só vale para a página lida, e a tabela do Floci, com os
   * quadros de outros testes, passa de uma página.
   */
  protected final List<Map<String, AttributeValue>> scan(String filter,
      Map<String, AttributeValue> values) {
    ScanRequest request = ScanRequest.builder().tableName(TABLE)
        .filterExpression(filter).expressionAttributeValues(values)
        .consistentRead(true).build();
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    awaited(dynamo.scanPaginator(request)
        .subscribe(page -> items.addAll(page.items())));
    return items;
  }

  private CardTarget cardTarget(CardId card) {
    return new CardTarget(workspace, card, Optional.empty(), request());
  }

  private static Optional<String> findEvent(List<Record> delivered,
      String type, CardId card) {
    for (Record streamRecord : delivered) {
      Map<String, AttributeValue> image = streamRecord.dynamodb().newImage();
      boolean match = image != null && "EVENT".equals(text(image, "sk"))
          && type.equals(text(image, "type"))
          && card.value().equals(text(image, "aggregateId"));
      if (match) {
        return Optional.of(text(image, "eventId"));
      }
    }
    return Optional.empty();
  }

  private static String text(Map<String, AttributeValue> image,
      String attribute) {
    AttributeValue value = image.get(attribute);
    return value == null ? null : value.s();
  }

  /** O valor do DynamoDB no JSON do evento do stream. */
  private static final class DynamoJson {

    private DynamoJson() {
    }

    static ObjectNode of(Map<String, AttributeValue> image) {
      ObjectNode node = JSON.createObjectNode();
      if (image == null) {
        return node;
      }
      for (Map.Entry<String, AttributeValue> entry : image.entrySet()) {
        node.set(entry.getKey(), value(entry.getValue()));
      }
      return node;
    }

    private static ObjectNode value(AttributeValue value) {
      ObjectNode node = JSON.createObjectNode();
      if (value.s() != null) {
        node.put("S", value.s());
      } else if (value.n() != null) {
        node.put("N", value.n());
      } else if (value.bool() != null) {
        node.put("BOOL", value.bool());
      } else if (value.hasM()) {
        node.set("M", of(value.m()));
      } else if (value.hasL()) {
        ArrayNode list = node.putArray("L");
        for (AttributeValue item : value.l()) {
          list.add(value(item));
        }
      } else {
        node.put("NULL", true);
      }
      return node;
    }
  }
}
