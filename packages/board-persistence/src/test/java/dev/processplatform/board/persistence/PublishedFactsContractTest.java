package dev.processplatform.board.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BindingFact.BindingActivated;
import dev.processplatform.board.core.domain.model.BindingFact.BindingRemoved;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.RunStartPoint;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.ContractSchemas;
import dev.processplatform.outbox.OutboxEvent;

/** O corpo gravado na outbox contra o esquema que o publicador confere. */
class PublishedFactsContractTest {

  private static final Authorship BY = MockedDynamo
      .by(new WorkspaceId("w-1"));
  private static final String ORDER = "pedido-4711";

  private final ContractSchemas schemas = new ContractSchemas();

  private List<String> refusals(DomainFact fact) {
    OutboxEvent event = new OutboxEvent("event-1", fact.type(), "w-1",
        fact.occurrence().aggregateId(), 1, "p-ana", "correlation-1",
        "cause-1", CommandRecords.ORIGIN, fact.occurrence().occurredAt(),
        CommandRecords.body(fact), 0, null);
    return schemas.refusals(fact.type(), event.message().orElseThrow());
  }

  private static RunStartRequested requested(String trigger,
      String occurrenceId, RunStartPoint start) {
    return new RunStartRequested(BY.occurrence("k-1"), "run-1", "k-1", "b-1",
        "pedidos", 2, "proc-1", 5, List.of("Aprovado"), trigger, null,
        occurrenceId, start);
  }

  private static RunStartPoint byMessage() {
    Map<String, Object> values = new HashMap<>();
    values.put("pedido", ORDER);
    values.put("itens", List.of(Map.of("quantidade", 2)));
    values.put("cupom", null);
    return RunStartPoint.byEvent("start-order", ProcessStart.Kind.MESSAGE,
        "def-order", values);
  }

  @Test
  void publishesTheBindingFactsInTheFormOfTheContract() {
    assertEquals(List.of(), refusals(new BindingActivated(
        BY.occurrence("b-1/pedidos"), "b-1", "pedidos", 2, "proc-1", 5,
        "event")));
    assertEquals(List.of(), refusals(new BindingRemoved(
        BY.occurrence("b-1/pedidos"), "b-1", "pedidos", 3)));
  }

  @Test
  void requestsTheStartWithoutTheFieldsThatDoNotApply() {
    RunStartRequested byColumn = requested("column", null, null);

    assertEquals(List.of(), refusals(byColumn));
    String body = CommandRecords.body(byColumn);
    assertFalse(body.contains("occurrenceId"));
    assertFalse(body.contains("start"));
  }

  @Test
  void requestsTheChosenStartWithoutNulls() {
    RunStartRequested chosen = requested("manual", null,
        RunStartPoint.plain("start-desk"));

    assertEquals(List.of(), refusals(chosen));
    assertTrue(CommandRecords.body(chosen).contains(
        "\"start\":{\"nodeId\":\"start-desk\",\"kind\":\"none\"}"));
  }

  @Test
  void requestsTheEventStartWithTheValuesAndTheirNulls() {
    RunStartRequested byEvent = requested("event", "occurrence-1",
        byMessage());

    assertEquals(List.of(), refusals(byEvent));
    String body = CommandRecords.body(byEvent);
    assertTrue(body.contains(ORDER));
    assertTrue(body.contains("\"cupom\":null"));
  }

  @Test
  void keepsWhatTheEventBroughtOutOfTheHistoryOfTheCard() {
    String history = CommandRecords
        .history(requested("event", "occurrence-1", byMessage()));

    assertFalse(history.contains(ORDER));
    assertFalse(history.contains("values"));
    assertTrue(history.contains("start-order"));
    assertTrue(CommandRecords.history(requested("column", null, null))
        .contains("run-1"));
  }
}
