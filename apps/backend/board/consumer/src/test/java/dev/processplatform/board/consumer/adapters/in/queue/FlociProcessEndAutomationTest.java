package dev.processplatform.board.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.ShutDownStub;
import dev.processplatform.board.consumer.adapters.in.stream.FlociAutomationScenario;
import dev.processplatform.board.core.application.service.ActivateBinding;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.PublishedVersion;
import dev.processplatform.board.core.domain.port.out.ProcessVersions;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.Message;

/**
 * O modelo "fim do processo move o cartão" contra o Floci: o {@code run.closed}
 * chega pela fila de entrada (uma fila SQS de verdade, criada no teste), entra
 * no mesmo handler da {@code board-inbox} e leva o cartão à conclusão só quando
 * a causa é {@code completed}. A reserva é liberada nos dois casos.
 */
@Tag("floci")
class FlociProcessEndAutomationTest extends FlociAutomationScenario {

  private final SqsAsyncClient sqs = SqsAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(StaticCredentialsProvider
          .create(AwsBasicCredentials.create("test", "test")))
      .build();
  private final ProcessVersions published = (requested, ref) -> Uni
      .createFrom()
      .item(new PublishedVersion(ref, true, Set.of("Em análise"), List.of()));
  private final CommandsHandler handler = new CommandsHandler(JSON,
      new InboxCommands(
          new ApplyMilestone(boards, columns, cards, bindings, waits,
              Duration.ofHours(24), clock),
          new CloseCardRun(cards, waits, clock),
          new ReleaseDelegatedSteps(cards, clock),
          new FinishDelegatedCard(boards, columns, cards, clock), runs, null,
          null, ShutDownStub.none()));
  private String queueUrl;

  @AfterEach
  void removeTheQueue() {
    if (queueUrl != null) {
      awaited(sqs.deleteQueue(delete -> delete.queueUrl(queueUrl)));
    }
  }

  @Test
  void aCompletedRunMovesTheCardToTheDoneColumnAndReleasesItsReservation()
      throws IOException {
    Contracts contracts = contracts();
    AutomationId automation = install(contracts.board(), "processEndMovesCard");
    CardId card = runningCard(contracts);
    String runId = runOf(card);
    String eventId = UUID.randomUUID().toString();
    String body = closed(eventId, card, contracts, runId, "completed")
        .toString();

    deliver(body);

    assertEquals(contracts.done(), stored(card).column());
    assertEquals(Optional.empty(), stored(card).run());
    assertEquals(1, runsOf(automation, eventId).size());
    assertEquals(ActionOutcome.APPLIED,
        runsOf(automation, eventId).get(0).actions().get(0).outcome());
    assertTrue(doneByAutomation(card, automation));
    int effects = causedBy(eventId);

    deliver(body);

    assertEquals(1, runsOf(automation, eventId).size());
    assertEquals(effects, causedBy(eventId));
    assertEquals(contracts.done(), stored(card).column());
  }

  @Test
  void aCancelledRunOnlyReleasesTheReservationAndLeavesTheCardWhereItIs()
      throws IOException {
    Contracts contracts = contracts();
    AutomationId automation = install(contracts.board(), "processEndMovesCard");
    CardId card = runningCard(contracts);
    String runId = runOf(card);
    String eventId = UUID.randomUUID().toString();

    deliver(closed(eventId, card, contracts, runId, "cancelled").toString());

    assertEquals(contracts.review(), stored(card).column());
    assertEquals(Optional.empty(), stored(card).run());
    assertTrue(runsOf(automation, eventId).stream()
        .flatMap(run -> run.actions().stream())
        .noneMatch(action -> action.outcome() == ActionOutcome.APPLIED));
  }

  /** Os quadros e o vínculo do processo, como o teste do handler da fila. */
  private Contracts contracts() {
    Board board = board("Contratos");
    ColumnId todo = column(board, "A fazer");
    ColumnId review = column(board, "Em revisão");
    ColumnId analysis = column(board, "Em análise");
    ColumnId done = doneColumn(board, "Feito");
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
    return new Contracts(board, todo, review, done);
  }

  /** O cartão criado em "A fazer" e levado ao gatilho, com a execução. */
  private CardId runningCard(Contracts contracts) {
    CardId card = card(contracts.board(), contracts.todo(),
        "Contrato de locação");
    move(card, contracts.review());
    return card;
  }

  private String runOf(CardId card) {
    return stored(card).run().orElseThrow().run().value();
  }

  private ObjectNode closed(String eventId, CardId card, Contracts contracts,
      String runId, String cause) {
    ObjectNode event = JSON.createObjectNode();
    event.put("version", "0");
    event.put("id", UUID.randomUUID().toString());
    event.put("detail-type", "run.closed.v1");
    event.put("source", "dev.processplatform.run");
    ObjectNode detail = event.putObject("detail");
    detail.put("eventId", eventId);
    detail.put("type", "run.closed.v1");
    detail.put("workspaceId", workspace.value());
    detail.put("aggregateId", runId);
    detail.put("aggregateVersion", 3);
    detail.put("actor", "system");
    detail.put("correlationId", "floci-correlation");
    detail.put("causationId", UUID.randomUUID().toString());
    detail.put("origin", "run");
    detail.put("occurredAt", clock.instant().toString());
    detail.putObject("body").put("runId", runId).put("cardId", card.value())
        .put("boardId", contracts.board().id().value()).put("cause", cause);
    return event;
  }

  /**
   * Manda o evento pela fila SQS do teste e entrega a mensagem recebida ao
   * handler, como a Lambda da {@code board-inbox} faria.
   */
  private void deliver(String eventJson) throws IOException {
    if (queueUrl == null) {
      queueUrl = awaited(sqs.createQueue(create -> create.queueName(
          "board-inbox-" + UUID.randomUUID()))).queueUrl();
    }
    awaited(sqs.sendMessage(send -> send.queueUrl(queueUrl)
        .messageBody(eventJson)));
    Message received = receivedFrom();
    ObjectNode batch = JSON.createObjectNode();
    batch.putArray("Records").addObject()
        .put("messageId", received.messageId())
        .put("body", received.body());
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        JSON.writeValueAsBytes(batch)), output, null);
    JsonNode reply = JSON.readTree(output.toString(StandardCharsets.UTF_8));
    assertEquals(0, reply.path("batchItemFailures").size());
  }

  /** A mensagem que a fila entregou, com até 30 s de espera. */
  private Message receivedFrom() {
    long giveUp = System.nanoTime() + Duration.ofSeconds(30).toNanos();
    while (System.nanoTime() < giveUp) {
      List<Message> received = awaited(sqs.receiveMessage(receive -> receive
          .queueUrl(queueUrl).waitTimeSeconds(5).maxNumberOfMessages(1)))
          .messages();
      if (!received.isEmpty()) {
        return received.get(0);
      }
    }
    throw new AssertionError("a mensagem não chegou à fila do teste");
  }

  private record Contracts(Board board, ColumnId todo, ColumnId review,
      ColumnId done) {
  }
}
