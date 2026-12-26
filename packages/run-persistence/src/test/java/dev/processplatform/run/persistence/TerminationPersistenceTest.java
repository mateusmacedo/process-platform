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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.ContractSchemas;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.TerminatedScope;
import dev.processplatform.run.core.domain.model.TerminatedScope.Subprocess;
import dev.processplatform.run.core.domain.model.Termination;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O Fim de término na tabela, na linha do tempo, na mensagem do encerramento e
 * nas medidas.
 */
class TerminationPersistenceTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Occurrence BY_SYSTEM = RunSamples.occurrence("system",
      "evt-1");
  private static final Termination STOP = new Termination("parar",
      "Encerrar tudo");
  private static final Outcome REFUSED = new Outcome(Outcome.Kind.REJECTED,
      "Recusado");
  private static final TerminatedScope PROCESS = new TerminatedScope(
      Optional.empty(), 2, 3, 1, 1);
  private static final TerminatedScope BLOCK = new TerminatedScope(
      Optional.of(new Subprocess("cotar", "Cotar")), 1, 0, 0, 0);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final List<String> lines = new ArrayList<>();
  private final DynamoRuns runs = new DynamoRuns(dynamo.client,
      MockedDynamo.CONFIG, dynamo.records(),
      new MetricLines("run-worker", MockedDynamo.CLOCK, lines::add));

  private static void assertBody(String expected, RunFact fact)
      throws JsonProcessingException {
    assertEquals(JSON.readTree(expected.replace('\'', '"')),
        JSON.readTree(EventBodies.of(fact)));
  }

  private static ProcessRun finishedBy(Finished finished) {
    Authorship bySystem = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-1"), MockedDynamo.NOW);
    return RunSamples.activeRun().project(finished, bySystem).state();
  }

  private static Optional<OutboxEvent> eventOf(RunFact fact) {
    Map<String, AttributeValue> item = OutboxItem.of(WORKSPACE, fact, "evt-1",
        RunSamples.STORED,
        new OutboxItem.Lineage(RunSamples.context(Actor.system(), "evt-1"),
            CausalChain.person()),
        MockedDynamo.NOW,
        new ChangeLog.Entry(OutboxItem.RESOURCE_TYPE, ChangeLog.Scope.NONE));
    return dev.processplatform.outbox.OutboxItem.eventOf(item);
  }

  /** As medidas que a gravação do fato escreveu. */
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
  void writesTheTerminationOfTheWholeProcess() throws JsonProcessingException {
    assertBody("{'runId':'r-1','level':'process','step':'parar',"
        + "'stepName':'Encerrar tudo','cancelledSteps':2,'cancelledItems':3,"
        + "'cancelledActivities':1,'droppedArrivals':1}",
        new RunFact.ScopeTerminated(BY_SYSTEM, STOP, PROCESS));
  }

  @Test
  void writesWhichSubprocessTheTerminationStopped()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','level':'subprocess','scope':'cotar',"
        + "'scopeName':'Cotar','step':'parar','stepName':'Encerrar tudo',"
        + "'cancelledSteps':1,'cancelledItems':0,'cancelledActivities':0,"
        + "'droppedArrivals':0}",
        new RunFact.ScopeTerminated(BY_SYSTEM, STOP, BLOCK));
  }

  @Test
  void writesTheActivityTheTerminationCancelled()
      throws JsonProcessingException {
    assertBody("{'runId':'r-1','activationId':'token-1','step':'pay',"
        + "'stepName':'Cobrar','activityTitle':'Requisição HTTP',"
        + "'termination':{'step':'parar','name':'Encerrar tudo'}}",
        new RunFact.ActivityCancelled(BY_SYSTEM, "token-1", "pay", "Cobrar",
            "Requisição HTTP", Optional.empty(), Optional.empty(),
            Optional.of(STOP)));
  }

  @Test
  void theClosingThatATerminationCausedFitsTheSchemaOfItsMessage() {
    JsonNode message = eventOf(new RunFact.RunClosed(BY_SYSTEM, "c-1", "b-1",
        "completed", Optional.of(REFUSED), Optional.empty(),
        Optional.of(STOP))).flatMap(OutboxEvent::message).orElseThrow();

    assertEquals(List.of(),
        new ContractSchemas().refusals("run.closed.v1", message));
    assertEquals("Encerrar tudo",
        message.findPath("termination").path("name").asText());
  }

  @Test
  void keepsWhichEndClosedTheRun() {
    ProcessRun run = finishedBy(new Finished(REFUSED, Optional.of(STOP)));

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, run,
        RunSamples.STORED);

    assertEquals(Optional.of(STOP),
        RunItem.toRun(item).closing().flatMap(Closing::termination));
  }

  @Test
  void theClosingWithoutATerminationIsWrittenAsBefore() {
    ProcessRun run = finishedBy(new Finished(REFUSED));

    Map<String, AttributeValue> item = RunItem.of(WORKSPACE, run,
        RunSamples.STORED);

    assertFalse(item.toString().contains("termination"));
    assertEquals(run.closing(), RunItem.toRun(item).closing());
  }

  @ParameterizedTest
  @CsvSource({"true,process", "false,subprocess"})
  void countsEachTerminatedLevelOnce(boolean whole, String level)
      throws JsonProcessingException {
    RunFact terminated = new RunFact.ScopeTerminated(BY_SYSTEM, STOP,
        whole ? PROCESS : BLOCK);

    List<JsonNode> measured = measuredBy(terminated);

    assertEquals(1, measured.size());
    assertEquals(1, measured.get(0).path("ScopeTerminated").asLong());
    assertEquals(level, measured.get(0).path("level").asText());
  }

  @Test
  void theDecisionThatIsNotOfAClockHasNoMeasure()
      throws JsonProcessingException {
    RunFact byAPerson = new RunFact.StepDecided(BY_SYSTEM,
        Optional.of("token-1"), "esperar", "Esperar", List.of("Seguir"),
        Optional.empty());

    assertTrue(measuredBy(byAPerson).isEmpty());
  }
}
