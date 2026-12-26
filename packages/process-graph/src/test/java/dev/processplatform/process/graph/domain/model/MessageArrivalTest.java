package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.MessageArrival.Destination;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion.Binding;

class MessageArrivalTest {

  private static final RunCorrelationKey ORDER = new RunCorrelationKey(
      "key-numero", "Pedido", List.of(new RunCorrelationKey.Part("prop-numero",
          "Número", RunKeyType.ANY, "mensagem.numero")));

  private static Candidate<String> waiting(String run, Object number) {
    return new Candidate<>(run, List.of(new RunKeyCriterion(ORDER,
        Binding.FILLED, Map.of("prop-numero", number), List.of())));
  }

  private static MessageArrival<String> arrive(Map<String, Object> payload,
      boolean startsProcess, List<Candidate<String>> candidates) {
    return MessageArrival.of(MessageCorrelation.recipients(payload, candidates,
        new ScriptedExpressions()), startsProcess);
  }

  @Test
  void theRunWithTheSameCorrelationComesBeforeTheStart() {
    MessageArrival<String> arrival = arrive(Map.of("numero", 7), true,
        List.of(waiting("run-7", 7.0), waiting("run-8", 8.0)));

    assertEquals(Destination.DELIVERED, arrival.destination());
    assertEquals(List.of("run-7"), arrival.receivers());
    assertEquals(CorrelationResult.MATCHED, arrival.correlation());
  }

  @Test
  void theMessageOfAnotherConversationStartsTheProcess() {
    MessageArrival<String> arrival = arrive(Map.of("numero", 9), true,
        List.of(waiting("run-7", 7.0)));

    assertEquals(Destination.STARTED, arrival.destination());
    assertTrue(arrival.receivers().isEmpty());
    assertEquals(CorrelationResult.UNMATCHED, arrival.correlation());
  }

  @Test
  void theMessageNobodyWaitsForStartsTheProcess() {
    assertEquals(Destination.STARTED,
        arrive(Map.of("numero", 9), true, List.of()).destination());
  }

  @Test
  void theMessageWithoutTheKeyOfARunStartsTheProcess() {
    MessageArrival<String> arrival = arrive(Map.of(), true,
        List.of(waiting("run-7", 7.0)));

    assertEquals(Destination.STARTED, arrival.destination());
    assertEquals(CorrelationResult.KEY_NOT_EXTRACTED, arrival.correlation());
  }

  @Test
  void theMessageThatServesManyRunsDoesNotStartOneMore() {
    MessageArrival<String> arrival = arrive(Map.of("numero", 7), true,
        List.of(waiting("run-a", 7.0), waiting("run-b", 7.0)));

    assertEquals(Destination.UNCLAIMED, arrival.destination());
    assertEquals(CorrelationResult.AMBIGUOUS, arrival.correlation());
  }

  @Test
  void withoutAStartTheMessageStaysUnclaimed() {
    assertEquals(Destination.UNCLAIMED,
        arrive(Map.of("numero", 9), false, List.of()).destination());
  }

  @Test
  void namesEachDestinationWithAStableValue() {
    assertEquals(List.of("delivered", "started", "unclaimed"),
        Arrays.stream(Destination.values()).map(Destination::value).toList());
  }
}
