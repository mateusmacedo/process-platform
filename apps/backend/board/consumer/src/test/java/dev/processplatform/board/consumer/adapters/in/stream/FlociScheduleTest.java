package dev.processplatform.board.consumer.adapters.in.stream;

import dev.processplatform.board.core.application.service.NoWorkspaceDeleted;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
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

import dev.processplatform.board.core.application.service.AddColumn;
import dev.processplatform.board.core.application.service.AutomationBoardPorts;
import dev.processplatform.board.core.application.service.AutomationRulePorts;
import dev.processplatform.board.core.application.service.CreateAutomation;
import dev.processplatform.board.core.application.service.CreateBoard;
import dev.processplatform.board.core.application.service.CreateCard;
import dev.processplatform.board.core.application.service.EditAutomation;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.application.service.RunScheduledAutomations;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.Outcome;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.Report;
import dev.processplatform.board.core.application.service.RunScheduledAutomations.ScheduleRun;
import dev.processplatform.board.core.application.service.RunStarts;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardSearch;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceGrants;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.persistence.CommandRecords;
import dev.processplatform.board.persistence.DynamoAutomationExecutions;
import dev.processplatform.board.persistence.DynamoAutomations;
import dev.processplatform.board.persistence.DynamoBindings;
import dev.processplatform.board.persistence.DynamoBoards;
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
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;

/**
 * A varredura das agendas contra o Floci (ADR 0047): dois disparos em instantes
 * diferentes, uma corrida no mesmo instante e uma agenda desligada.
 *
 * <p>
 * WHY: um JUnit sem {@code @QuarkusTest}, como o {@code FlociAutomationsTest}.
 * O relógio é injetado, então a agenda dispara no instante que o teste escolhe,
 * sem esperar minutos reais.
 */
@Tag("floci")
class FlociScheduleTest {

  private static final String TABLE = "process-platform-local-board";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration INTERVAL = Duration.ofMinutes(1);
  private static final Duration WAIT = Duration.ofSeconds(60);
  private static final Duration POLL = Duration.ofMillis(500);
  private static final PersonId ANA = new PersonId("p-floci-ana");

  private final ClientOverrideConfiguration patience = ClientOverrideConfiguration
      .builder().apiCallAttemptTimeout(Duration.ofSeconds(30))
      .apiCallTimeout(PATIENCE).build();
  private final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(StaticCredentialsProvider
          .create(AwsBasicCredentials.create("test", "test")))
      .overrideConfiguration(patience).build();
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
  private final DynamoCardTypes cardTypes = new DynamoCardTypes(enhanced, table,
      records);
  private final DynamoBindings bindings = new DynamoBindings(enhanced, table,
      records);
  private final DynamoAutomations automations = new DynamoAutomations(enhanced,
      table, records);
  private final DynamoAutomationExecutions executions = new DynamoAutomationExecutions(
      dynamo, table, records, clock);
  private final CelExpressionEngine engine = new CelExpressionEngine(10_000);
  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final Grants grants = requested -> Uni.createFrom()
      .item(new WorkspaceGrants(requested, ANA, Set.of(BoardPermission.CREATE,
          BoardPermission.UPDATE, BoardPermission.READ,
          BoardPermission.START_EXECUTIONS)));

  /**
   * Apaga só os itens do workspace deste teste.
   *
   * <p>
   * WHY: o filtro só vale para a página lida, e a tabela do Floci, com os
   * quadros de outros testes, passa de uma página.
   */
  @AfterEach
  void removeTheWorkspace() {
    ScanRequest scan = ScanRequest.builder().tableName(TABLE)
        .filterExpression("begins_with(pk, :workspace)")
        .expressionAttributeValues(Map.of(":workspace",
            AttributeValue.fromS("WS#" + workspace.value() + "#")))
        .consistentRead(true).build();
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    awaited(dynamo.scanPaginator(scan)
        .subscribe(page -> items.addAll(page.items())));
    for (Map<String, AttributeValue> item : items) {
      awaited(dynamo.deleteItem(DeleteItemRequest.builder().tableName(TABLE)
          .key(Map.of("pk", item.get("pk"), "sk", item.get("sk"))).build()));
    }
  }

  @Test
  void aScheduleFiresOncePerInstantAndAConcurrentSweepOfTheSameInstantWinsOnce() {
    Board board = board();
    ColumnId todo = column(board, "A fazer");
    ColumnId doing = column(board, "Fazendo");
    Automation agenda = schedule(board, todo, doing);
    Instant first = nextFire(agenda.id());
    CardId firstCard = card(board, todo, "Caixa 1");
    CardId secondCard = card(board, todo, "Caixa 2");

    awaitInColumn(board, todo, 2);
    Report firstSweep = sweepAt(first);

    assertEquals(Outcome.RAN, outcomeOf(firstSweep, agenda.id()));
    assertEquals(doing, column(firstCard));
    assertEquals(doing, column(secondCard));

    Instant second = first.plus(INTERVAL);
    CardId thirdCard = card(board, todo, "Caixa 3");
    awaitInColumn(board, todo, 1);

    Report secondSweep = sweepAt(second);

    assertEquals(Outcome.RAN, outcomeOf(secondSweep, agenda.id()));
    assertEquals(doing, column(thirdCard));

    Instant third = second.plus(INTERVAL);
    CardId racedCard = card(board, todo, "Caixa 4");
    awaitInColumn(board, todo, 1);

    List<Report> concurrent = concurrentSweeps(third);

    long ranByEither = concurrent.stream()
        .filter(report -> outcomeOf(report, agenda.id()) == Outcome.RAN)
        .count();
    assertEquals(1, ranByEither);
    assertEquals(doing, column(racedCard));
    String eventId = agenda.id().value() + ":" + third + ":"
        + racedCard.value();
    assertNotNull(awaited(executions.find(workspace, board.id(), agenda.id(),
        eventId)));
  }

  @Test
  void aDisabledScheduleDoesNotFireAnyMore() {
    Board board = board();
    ColumnId todo = column(board, "A fazer");
    ColumnId doing = column(board, "Fazendo");
    Automation agenda = schedule(board, todo, doing);
    CardId card = card(board, todo, "Caixa");
    Instant due = nextFire(agenda.id());

    Automation disabled = edit(agenda, false, doing);
    awaitInColumn(board, todo, 1);
    Report report = sweepAt(due.plus(INTERVAL));

    assertFalse(disabled.definition().enabled());
    assertFalse(report.runs().stream()
        .anyMatch(run -> run.automation().equals(agenda.id())));
    assertEquals(todo, column(card));
    assertTrue(awaited(automations.dueSchedules(due.plus(INTERVAL), 1000))
        .stream().noneMatch(item -> item.id().equals(agenda.id())));
  }

  private Report sweepAt(Instant now) {
    return awaited(useCase(now).execute(50));
  }

  /** Duas varreduras do mesmo instante, em paralelo, sobre as mesmas tabelas. */
  private List<Report> concurrentSweeps(Instant now) {
    CompletableFuture<Report> first = useCase(now).execute(50).subscribe()
        .asCompletionStage().toCompletableFuture();
    CompletableFuture<Report> second = useCase(now).execute(50).subscribe()
        .asCompletionStage().toCompletableFuture();
    return List.of(awaited(first), awaited(second));
  }

  private RunScheduledAutomations useCase(Instant now) {
    Clock at = Clock.fixed(now, ZoneOffset.UTC);
    RunAutomations runs = new RunAutomations(
        new AutomationBoardPorts(boards, columns, cardTypes, bindings), cards,
        new AutomationRulePorts(automations, engine,
            new JsonSchemaCardFieldsValidator()),
        executions, at, NoWorkspaceDeleted.check());
    return new RunScheduledAutomations(boards, cards, automations, runs, at,
        NoWorkspaceDeleted.check(), (unreadable, cause) -> {
        });
  }

  private static Outcome outcomeOf(Report report, AutomationId automation) {
    return report.runs().stream()
        .filter(run -> run.automation().equals(automation))
        .map(ScheduleRun::outcome).findFirst().orElse(null);
  }

  /**
   * O próximo disparo da agenda, como a tabela o guarda. Espera até o índice
   * {@code gsi6} mostrá-la, porque a leitura dele é eventualmente consistente.
   */
  private Instant nextFire(AutomationId automation) {
    return await("the schedule never showed up in the gsi6").atMost(WAIT)
        .pollInterval(POLL)
        .until(() -> nextFireOf(automation), Optional::isPresent).get();
  }

  private Optional<Instant> nextFireOf(AutomationId automation) {
    return awaited(automations.dueSchedules(
        clock.instant().plus(Duration.ofDays(1)), 1000)).stream()
        .filter(due -> due.id().equals(automation))
        .map(ScheduledAutomation::nextFireAt).findFirst();
  }

  /**
   * Espera os cartões da coluna aparecerem na leitura por coluna (o {@code gsi1}
   * é eventualmente consistente) antes de cada varredura.
   */
  private void awaitInColumn(Board board, ColumnId column, int count) {
    await("the column never showed " + count + " cards").atMost(WAIT)
        .pollInterval(POLL)
        .until(() -> cardsIn(board, column).size() == count);
  }

  private List<Card> cardsIn(Board board, ColumnId column) {
    return awaited(cards.list(workspace, new Cards.Listing(board.id(), column,
        CardSearch.of(null, board.codePrefix()), null, 100))).cards();
  }

  private ColumnId column(CardId card) {
    return awaited(cards.find(workspace, card)).column();
  }

  private Board board() {
    return awaited(new CreateBoard(grants, boards,
        () -> new BoardId("b-" + UUID.randomUUID()), clock)
        .execute(new CreateBoard.Command(workspace, "Compras",
            CodePrefix.standard(), request())));
  }

  private ColumnId column(Board board, String name) {
    return awaited(new AddColumn(grants, boards, columns,
        () -> new ColumnId("c-" + UUID.randomUUID()), clock)
        .execute(new AddColumn.Command(workspace, board.id(), name,
            request())))
        .id();
  }

  private CardId card(Board board, ColumnId column, String title) {
    return awaited(new CreateCard(grants, boards, columns, cards,
        new RunStarts(bindings, () -> new RunId("run-" + UUID.randomUUID())),
        () -> new CardId("card-" + UUID.randomUUID()), clock)
        .execute(new CreateCard.Command(workspace, board.id(), column, title,
            "", Optional.empty(), request())))
        .card().id();
  }

  /** A agenda de um minuto que move os cartões da coluna de origem. */
  private Automation schedule(Board board, ColumnId source, ColumnId target) {
    Automation.Definition definition = new Automation.Definition(
        "Agenda " + UUID.randomUUID(), true,
        new AutomationTrigger.Schedule(INTERVAL, source), Optional.empty(),
        List.of(new AutomationAction.MoveCard(CardSubject.EVENT_CARD,
            new ColumnTarget.Fixed(target))));
    return awaited(new CreateAutomation(grants,
        new AutomationBoardPorts(boards, columns, cardTypes, bindings),
        (workspaceId, person) -> Uni.createFrom().nullItem(),
        new AutomationRulePorts(automations, engine,
            new JsonSchemaCardFieldsValidator()),
        () -> new AutomationId("a-" + UUID.randomUUID()), clock)
        .execute(new CreateAutomation.Command(workspace, board.id(),
            definition, request())));
  }

  /** Desliga a agenda, mantendo a definição e o destino dela. */
  private Automation edit(Automation current, boolean enabled,
      ColumnId target) {
    Automation.Definition definition = new Automation.Definition(
        current.definition().name(), enabled, current.definition().trigger(),
        Optional.empty(), List.of(new AutomationAction.MoveCard(
            CardSubject.EVENT_CARD, new ColumnTarget.Fixed(target))));
    return awaited(new EditAutomation(grants,
        new AutomationBoardPorts(boards, columns, cardTypes, bindings),
        (workspaceId, person) -> Uni.createFrom().nullItem(),
        new AutomationRulePorts(automations, engine,
            new JsonSchemaCardFieldsValidator()),
        clock)
        .execute(new EditAutomation.Command(workspace, current.board(),
            current.id(), current.revision(), definition, request())));
  }

  private static CommandRequest request() {
    return new CommandRequest(new IdempotencyKey("req-" + UUID.randomUUID()),
        "hash-" + UUID.randomUUID(), "corr-" + UUID.randomUUID());
  }

  private static <T> T awaited(Uni<T> uni) {
    return uni.await().atMost(PATIENCE);
  }

  private static <T> T awaited(CompletableFuture<T> pending) {
    return pending
        .orTimeout(PATIENCE.toSeconds(), java.util.concurrent.TimeUnit.SECONDS)
        .join();
  }
}
