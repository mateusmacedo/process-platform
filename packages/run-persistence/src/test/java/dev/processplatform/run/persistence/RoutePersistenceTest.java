package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.MockedDynamo.await;
import static dev.processplatform.run.persistence.RunSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.EventRace;
import dev.processplatform.run.core.domain.model.EventRace.Branch;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.RunStartTaken;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.StartTaken;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O Início usado, as entradas da chamada e a corrida de um gateway de eventos na
 * tabela, na linha do tempo e nas medidas.
 */
class RoutePersistenceTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Occurrence BY_SYSTEM = RunSamples.occurrence("system",
      "evt-1");
  private static final StartTaken BY_MESSAGE = new StartTaken("pedido",
      "Pedido recebido", Optional.of("message"), Optional.of("Pedido"));
  private static final StartTaken BY_TIME = new StartTaken("diario",
      "Todo dia", Optional.of("timer"), Optional.empty());
  private static final StartTaken BY_HAND = new StartTaken("manual",
      "Aberto à mão", Optional.empty(), Optional.empty());

  private final MockedDynamo dynamo = new MockedDynamo();
  private final List<String> lines = new ArrayList<>();
  private final DynamoRuns runs = new DynamoRuns(dynamo.client,
      MockedDynamo.CONFIG, dynamo.records(),
      new MetricLines("run-worker", MockedDynamo.CLOCK, lines::add));

  private static EventRace raceWonBy(Optional<String> trigger) {
    return new EventRace(new Branch("espera", "Resposta ou prazo"),
        new Branch("resposta", "Resposta"), trigger,
        List.of(new Branch("prazo", "Prazo")));
  }

  private static void assertBody(String expected, RunFact fact)
      throws JsonProcessingException {
    assertEquals(JSON.readTree(expected.replace('\'', '"')),
        JSON.readTree(EventBodies.of(fact)));
  }

  private static ProcessRun startedBy(StartTaken start) {
    Authorship bySystem = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-1"), MockedDynamo.NOW);
    return RunSamples.activeRun().project(new RunStartTaken(start), bySystem)
        .state();
  }

  private List<JsonNode> measuredBy(RunFact fact)
      throws JsonProcessingException {
    dynamo.acceptsWrites();
    await(runs.save(WORKSPACE, Change.of(RunSamples.activeRun(), fact),
        RunSamples.context(Actor.system(), "evt-1")));
    List<JsonNode> measured = new ArrayList<>();
    for (String line : lines) {
      measured.add(JSON.readTree(line));
    }
    return measured;
  }

  @Test
  void writesTheStartOfAMessageWithTheNameOfIt()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'pedido','stepName':'Pedido recebido',"
        + "'trigger':'message','eventName':'Pedido'}",
        new RunFact.RunStartTaken(BY_SYSTEM, BY_MESSAGE));
  }

  @Test
  void leavesOutWhatAStartWithoutAnEventDoesNotHave()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'diario','stepName':'Todo dia',"
        + "'trigger':'timer'}",
        new RunFact.RunStartTaken(BY_SYSTEM, BY_TIME));
    assertBody("{'runId':'r-1','step':'manual','stepName':'Aberto à mão'}",
        new RunFact.RunStartTaken(BY_SYSTEM, BY_HAND));
  }

  @Test
  void writesOnlyTheNamesOfTheInputsOfTheCall()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','inputs':['pedido','valor']}",
        new RunFact.InputsReceived(BY_SYSTEM, List.of("pedido", "valor")));
  }

  @Test
  void writesWhoWonTheRaceAndWhoLostIt() throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'espera','stepName':"
        + "'Resposta ou prazo','winner':{'step':'resposta','stepName':"
        + "'Resposta','trigger':'message'},'lost':[{'step':'prazo',"
        + "'stepName':'Prazo'}]}",
        new RunFact.EventRaceDecided(BY_SYSTEM,
            raceWonBy(Optional.of("message"))));
  }

  @Test
  void leavesOutTheTriggerNobodyKnows() throws JsonProcessingException {
    assertBody("{'runId':'r-1','step':'espera','stepName':"
        + "'Resposta ou prazo','winner':{'step':'resposta','stepName':"
        + "'Resposta'},'lost':[{'step':'prazo','stepName':'Prazo'}]}",
        new RunFact.EventRaceDecided(BY_SYSTEM, raceWonBy(Optional.empty())));
  }

  @Test
  void keepsTheStartOfTheRun() {
    for (StartTaken start : List.of(BY_MESSAGE, BY_TIME, BY_HAND)) {
      Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
          startedBy(start), RunSamples.STORED);

      assertEquals(Optional.of(start), RunItem.toRun(item).start());
    }
  }

  @Test
  void theRunWithoutAChosenStartIsWrittenAsBefore() {
    Map<String, AttributeValue> item = RunItem.of(WORKSPACE,
        RunSamples.activeRun(), RunSamples.STORED);

    assertFalse(item.containsKey("start"));
    assertEquals(Optional.empty(), RunItem.toRun(item).start());
  }

  @Test
  void countsEachRaceWithTheTypeOfTheEventThatWon()
      throws JsonProcessingException {
    List<JsonNode> measured = measuredBy(new RunFact.EventRaceDecided(
        BY_SYSTEM, raceWonBy(Optional.of("timer"))));

    assertEquals(1, measured.size());
    assertEquals(1, measured.get(0).path("EventRaceDecided").asLong());
    assertEquals("timer", measured.get(0).path("winnerTrigger").asText());
  }

  @Test
  void theStartOfTheRunHasNoMeasureOfItsOwn() throws JsonProcessingException {
    assertTrue(measuredBy(new RunFact.RunStartTaken(BY_SYSTEM, BY_MESSAGE))
        .isEmpty());
  }
}
