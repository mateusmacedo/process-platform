package dev.processplatform.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunBoundaryTimer;
import dev.processplatform.process.graph.domain.model.RunCollection;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.RunStepTimer;
import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.RunToken;

/**
 * O estado da execução no JSON que uma continuação carrega: o que se lê de
 * volta é igual ao que se gravou, com o ciclo da borda no meio.
 *
 * <p>
 * NOTE: o teste mora aqui porque o núcleo não tem Jackson, e o mapeador repete
 * a configuração do conversor padrão do Temporal, o que o worker usa.
 */
class RunStateJsonTest {

  private static final ObjectMapper JSON = JsonMapper.builder()
      .addModule(new JavaTimeModule())
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
      .disable(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
      .visibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.ANY)
      .build();
  private static final Instant START = Instant
      .parse("2026-01-31T12:00:00.123456789Z");
  private static final RunTimer SECOND = new RunTimer(null, null, "R3/PT1H", 2,
      START);

  private static <T> T readBack(T written, Class<T> type) throws Exception {
    return JSON.readValue(JSON.writeValueAsString(written), type);
  }

  @Test
  void theStateKeepsTheOccurrenceAndTheStartOfTheCycle() throws Exception {
    RunState state = new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-4", "fe", RunToken.State.PENDING)), 5,
        List.of("s"),
        Map.of("a",
            new RunStepData(Map.of("total", 7.0), null, "ok", Map.of())),
        null, new RunState.Milestone("Recebido", 1), Map.of("fe", 1),
        Map.of("fe",
            new RunCollection(List.of("x", "y"), 2, Map.of("token-4", 1),
                List.of(Map.of("aprovado", true)), 1, null)),
        List.of(),
        List.of(new RunBoundaryTimer("fe", "token-4", "aviso", SECOND),
            new RunBoundaryTimer("fe", "token-4", "prazo",
                new RunTimer("2026-12-25T10:00Z", null))));

    RunState read = readBack(state, RunState.class);

    assertEquals(state, read);
    assertEquals(Instant.parse("2026-01-31T14:00:00.123456789Z"),
        read.boundaryTimers().get(0).timer().dueAt(Instant.EPOCH));
  }

  /** NOTE: a coleção gravada antes da repetição das tarefas não a traz. */
  @Test
  void readsTheItemsWrittenBeforeTheRepetitionOfTasks() throws Exception {
    RunCollection read = JSON.readValue("""
        {"items":["x","y"],"nextIndex":1,"openItems":{"token-4":0},
         "results":[null,null],"done":0}
        """, RunCollection.class);

    assertNull(read.repetition());
  }

  @Test
  void theStateKeepsTheTimeAStepOfTheFlowWaitsFor() throws Exception {
    RunState state = new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-2", "w", RunToken.State.PENDING)), 3,
        List.of("s"), Map.of(), null, null, Map.of(), Map.of(), List.of(),
        List.of(),
        List.of(new RunStepTimer("w", "token-2",
            new RunTimer(null, null, "R/P1D", 1, START))));

    RunState read = readBack(state, RunState.class);

    assertEquals(state, read);
    assertEquals(Instant.parse("2026-02-01T12:00:00.123456789Z"),
        read.stepTimers().get(0).timer().dueAt(Instant.EPOCH));
  }

  /** O histórico em andamento foi gravado sem o tempo das etapas do fluxo. */
  @Test
  void readsTheStateWrittenBeforeTheTimeOfTheFlow() throws Exception {
    RunState written = new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-2", "t", RunToken.State.PENDING)), 3,
        List.of("s"), Map.of(), null, null, Map.of(), Map.of(), List.of(),
        List.of());
    ObjectNode before = JSON.valueToTree(written);
    before.remove("stepTimers");

    RunState read = JSON.treeToValue(before, RunState.class);

    assertEquals(written, read);
    assertEquals(List.of(), read.stepTimers());
  }

  @Test
  void theMigrationKeepsTheCycleInTheMiddle() throws Exception {
    ResumeEntry.BoundaryDue due = new ResumeEntry.BoundaryDue("aviso",
        SECOND.dueAt(START), SECOND);

    assertEquals(due, readBack(due, ResumeEntry.BoundaryDue.class));
  }

  @Test
  void readsTheClockWrittenBeforeTheCycles() throws Exception {
    RunBoundaryTimer clock = JSON.readValue("""
        {"step":"t","token":"token-2","exception":"prazo",
         "timer":{"timeDate":null,"timeDuration":"PT2H"}}
        """, RunBoundaryTimer.class);
    ResumeEntry.BoundaryDue due = JSON.readValue("""
        {"exception":"prazo","dueAt":"2026-12-25T10:00:00Z"}
        """, ResumeEntry.BoundaryDue.class);

    assertEquals(new RunBoundaryTimer("t", "token-2", "prazo",
        new RunTimer(null, "PT2H")), clock);
    assertEquals(new ResumeEntry.BoundaryDue("prazo",
        Instant.parse("2026-12-25T10:00:00Z")), due);
  }
}
