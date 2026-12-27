package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.StartSchedule;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.StartClock;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.StartSubscription;
import dev.processplatform.run.worker.CapturedLog;
import io.temporal.testing.WorkflowReplayer;

/**
 * O agendamento de um Início por tempo: cada ocorrência no instante dela, as
 * atrasadas, a troca e a remoção do vínculo, e as linhas e medidas de cada caso.
 */
class StartTimerTest {

  private static final Instant ACTIVATED = StartSamples.ACTIVATED;
  private static final String CORRELATION = "evt-activated";
  private static final String TIMER = "t";
  private static final String HOURLY = "R/PT1H";
  private static final String TWICE = "R2/PT1H";
  private static final String THREE_TIMES = "R3/PT1H";
  private static final Duration PAST_THE_FIRST = Duration.ofMinutes(90);
  private static final int VERSION = StartSamples.BINDING.version();
  private static final int NEWER = VERSION + 1;

  private static final String OCCURRED = "Ocorrência de Início vínculo=";
  private static final String REFUSED = "Ocorrência de Início recusada";
  private static final String OVERDUE = "Disparos de Início atrasados";
  private static final String ENDED = "Agendamento de Início encerrado";
  private static final String ONE_PM = "2026-12-10T13:00:00Z";
  private static final String TWO_PM = "2026-12-10T14:00:00Z";
  private static final String THREE_PM = "2026-12-10T15:00:00Z";

  private static TimerStartInput input(int version, StartSubscription timer) {
    BindingRef binding = new BindingRef(StartSamples.BINDING.key(), version);
    return TimerStartInput.of(StartSamples.bindingOf(binding, timer), timer, 0,
        CORRELATION);
  }

  private static TimerStartInput every(int version, String cycle) {
    return input(version, StartSamples.byCycle(TIMER, cycle));
  }

  /** O Início com outro agendamento, contado do instante dado. */
  private static StartSubscription since(Instant activated, String cycle) {
    return new StartSubscription(TIMER, "Início t", EventDefinition.Type.TIMER,
        "def-t", Optional.empty(),
        Optional.of(new StartClock(new StartSchedule(null, cycle, null),
            activated)),
        Optional.empty());
  }

  private static String occurrence(String instant) {
    return "b-1/k-buy/t/" + instant;
  }

  private static String firedAt(String instant, int version) {
    return occurrence(instant) + " v" + version;
  }

  /** As linhas que começam assim, sem o atraso, que muda a cada rodada. */
  private static List<String> told(CapturedLog log, String start) {
    return log.messagesStartingWith(start).stream()
        .map(line -> line.replaceFirst(" atraso=\\d+ms$", "")).distinct()
        .toList();
  }

  private static String line(int version, String instant, String result,
      String run) {
    return "Ocorrência de Início vínculo=k-buy versão=" + version
        + " nó=t gatilho=timer occurrenceId=" + occurrence(instant)
        + " resultado=" + result + " run=" + run;
  }

  private static String ended(int version, String reason, int occurrences) {
    return "Agendamento de Início encerrado vínculo=k-buy versão=" + version
        + " nó=t motivo=" + reason + " ocorrências=" + occurrences;
  }

  private static List<String> resultsIn(CapturedMeasures measures) {
    return measures.linesOf(MetricLines.START_OCCURRENCES).stream()
        .map(line -> line.path("result").asText()).toList();
  }

  private static List<Long> delaysIn(CapturedMeasures measures) {
    return measures.linesOf(MetricLines.TIMER_FIRE_DELAY).stream()
        .map(line -> line.path(MetricLines.TIMER_FIRE_DELAY).asLong())
        .toList();
  }

  /**
   * Responde ao disparo só depois de os pedidos chegarem ao workflow, que os
   * encontra juntos quando o disparo volta.
   */
  private static TimerStartOutcome after(CountDownLatch requested,
      TimerStartOutcome outcome) {
    try {
      assertTrue(requested.await(10, TimeUnit.SECONDS));
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
    return outcome;
  }

  private static void awaitTheFirstRequest(TimerStartRig rig) {
    Instant deadline = Instant.now().plusSeconds(10);
    while (rig.starts().asked().isEmpty()) {
      if (Instant.now().isAfter(deadline)) {
        throw new AssertionError("nenhum disparo foi pedido");
      }
      Thread.onSpinWait();
    }
  }

  @Test
  void eachOccurrenceFiresAtItsInstantUntilTheCycleEnds() {
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        CapturedMeasures measures = new CapturedMeasures();
        TimerStartRig rig = new TimerStartRig()) {
      rig.schedule(every(VERSION, THREE_TIMES));
      rig.awaitEnd();

      assertEquals(
          Stream.of(ONE_PM, TWO_PM, THREE_PM)
              .map(instant -> firedAt(instant, VERSION)).toList(),
          rig.fired());
      assertEquals(
          List.of(line(VERSION, ONE_PM, "fired", "r-1"),
              line(VERSION, TWO_PM, "fired", "r-2"),
              line(VERSION, THREE_PM, "fired", "r-3")),
          told(log, OCCURRED));
      assertEquals(List.of(ended(VERSION, "exhausted", 3)), told(log, ENDED));
      assertEquals(List.of(), log.warnings());
      log.assertCorrelated(OCCURRED, StartSamples.WORKSPACE.value(),
          CORRELATION);
      assertEquals("b-1",
          log.lineStartingWith(OCCURRED).getMdc(LogContext.BOARD_ID));
      assertEquals(List.of("fired", "fired", "fired"), resultsIn(measures));
      assertEquals(3, delaysIn(measures).size());
    }
  }

  @Test
  void theMeasuresTellTheTriggerTheResultAndTheWorkspace() {
    try (CapturedMeasures measures = new CapturedMeasures();
        TimerStartRig rig = new TimerStartRig()) {
      rig.schedule(every(VERSION, "R1/PT1H"));
      rig.awaitEnd();

      JsonNode counted = measures.linesOf(MetricLines.START_OCCURRENCES)
          .getFirst();
      assertEquals(1, counted.path(MetricLines.START_OCCURRENCES).asInt());
      assertEquals("timer", counted.path("trigger").asText());
      assertEquals("w-1", counted.path("workspaceId").asText());
      assertEquals("start", measures.linesOf(MetricLines.TIMER_FIRE_DELAY)
          .getFirst().path("timerKind").asText());
    }
  }

  @Test
  void theDateIsReadInTheTimeZoneOfTheStart() {
    try (TimerStartRig rig = new TimerStartRig()) {
      rig.schedule(input(VERSION, StartSamples.timed(TIMER, new StartSchedule(
          "2026-12-10T10:00:00", null, "America/Sao_Paulo"))));
      rig.awaitEnd();

      assertEquals(List.of(firedAt(ONE_PM, VERSION)), rig.fired());
    }
  }

  @Test
  void theDateAlreadyPastFiresOnceAndIsLateOnlySinceTheActivation() {
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        CapturedMeasures measures = new CapturedMeasures();
        TimerStartRig rig = new TimerStartRig()) {
      rig.schedule(input(VERSION,
          StartSamples.byDate(TIMER, "2026-12-10T08:00:00Z")));
      rig.awaitEnd();

      assertEquals(List.of(firedAt("2026-12-10T08:00:00Z", VERSION)),
          rig.fired());
      assertEquals(List.of(), told(log, OVERDUE));
      assertEquals(List.of(ended(VERSION, "exhausted", 1)), told(log, ENDED));
      assertTrue(delaysIn(measures).getFirst() < Duration.ofMinutes(1)
          .toMillis(), measures.lines().toString());
    }
  }

  /** O worker volta três horas e meia depois da ativação. */
  @Test
  void theOverdueOnesAreToldInOneLineAndFireInOrder() {
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        TimerStartRig rig = new TimerStartRig(
            ACTIVATED.plus(Duration.ofMinutes(210)))) {
      rig.schedule(every(VERSION, "R5/PT1H"));
      rig.awaitEnd();

      assertEquals(
          Stream
              .of(ONE_PM, TWO_PM, THREE_PM, "2026-12-10T16:00:00Z",
                  "2026-12-10T17:00:00Z")
              .map(instant -> firedAt(instant, VERSION)).toList(),
          rig.fired());
      assertEquals(
          List.of("Disparos de Início atrasados; eles saem agora, um a um, na"
              + " ordem vínculo=k-buy versão=3 nó=t quantidade=3 instantes=["
              + ONE_PM + ", " + TWO_PM + ", " + THREE_PM + "]"),
          log.messagesStartingWith(OVERDUE));
      assertEquals(1, log.warnings().size());
      log.assertCorrelated(OVERDUE, StartSamples.WORKSPACE.value(),
          CORRELATION);
    }
  }

  /**
   * NOTE: o histórico deste cenário é o {@code start-timer} do
   * {@link RecordedHistoriesReplayTest}: o segundo do agendamento, com a troca
   * de versão, o disparo e o fim. O primeiro, que acaba no recomeço, é repetido
   * aqui.
   */
  @Test
  void theNewVersionOfTheBindingGoesOnWithTheSameCount() {
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        TimerStartRig rig = new TimerStartRig()) {
      rig.schedule(every(VERSION, TWICE));
      String first = rig.history();
      rig.sleep(PAST_THE_FIRST);
      rig.current().rearm(every(NEWER, TWICE));
      rig.awaitEnd();
      List<String> lines = log.messages();

      assertEquals(List.of(firedAt(ONE_PM, VERSION), firedAt(TWO_PM, NEWER)),
          rig.fired());
      assertEquals(List.of(ended(NEWER, "exhausted", 2)), told(log, ENDED));
      assertDoesNotThrow(() -> WorkflowReplayer.replayWorkflowExecution(
          rig.client().fetchHistory(TimerStartRig.ID, first),
          StartTimer.class));
      assertDoesNotThrow(() -> WorkflowReplayer.replayWorkflowExecution(
          rig.client().fetchHistory(TimerStartRig.ID), StartTimer.class));
      assertEquals(lines, log.messages());
      WorkflowRig.recordHistory(rig.client(), TimerStartRig.ID, "start-timer");
    }
  }

  @Test
  void anotherScheduleStartsItsOwnCount() {
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        TimerStartRig rig = new TimerStartRig()) {
      rig.schedule(every(VERSION, HOURLY));
      rig.sleep(PAST_THE_FIRST);
      rig.current().rearm(input(NEWER,
          since(ACTIVATED.plus(Duration.ofMinutes(90)), "R2/PT30M")));
      rig.awaitEnd();

      assertEquals(
          List.of(firedAt(ONE_PM, VERSION), firedAt(TWO_PM, NEWER),
              firedAt("2026-12-10T14:30:00Z", NEWER)),
          rig.fired());
      assertEquals(List.of(ended(NEWER, "exhausted", 2)), told(log, ENDED));
    }
  }

  @Test
  void theSameVersionDeliveredAgainDoesNotRestartTheWait() {
    try (CapturedMeasures measures = new CapturedMeasures();
        TimerStartRig rig = new TimerStartRig()) {
      rig.schedule(every(VERSION, "R1/PT1H"));
      rig.sleep(Duration.ofMinutes(30));
      rig.current().rearm(every(VERSION, "R1/PT1H"));
      rig.awaitEnd();

      assertEquals(List.of(firedAt(ONE_PM, VERSION)), rig.fired());
      assertTrue(delaysIn(measures).getFirst() < Duration.ofMinutes(1)
          .toMillis(), measures.lines().toString());
    }
  }

  @Test
  void theClosingEndsTheTimerWithItsReason() {
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        TimerStartRig rig = new TimerStartRig()) {
      rig.schedule(every(VERSION, HOURLY));
      rig.sleep(PAST_THE_FIRST);
      rig.current().close(new TimerStartClosing(VERSION, "removed"));
      rig.awaitEnd();

      assertEquals(List.of(firedAt(ONE_PM, VERSION)), rig.fired());
      assertEquals(List.of(ended(VERSION, "removed", 1)), told(log, ENDED));
      log.assertCorrelated(ENDED, StartSamples.WORKSPACE.value(), CORRELATION);
    }
  }

  @Test
  void theClosingOfAnOlderVersionChangesNothing() {
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        TimerStartRig rig = new TimerStartRig()) {
      rig.schedule(every(VERSION, TWICE));
      rig.current().close(new TimerStartClosing(VERSION - 1, "replaced"));
      rig.awaitEnd();

      assertEquals(2, rig.fired().size());
      assertEquals(List.of(ended(VERSION, "exhausted", 2)), told(log, ENDED));
    }
  }

  @Test
  void theNewerVersionThatComesWithTheClosingKeepsTheTimer() {
    CountDownLatch requested = new CountDownLatch(1);
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        TimerStartRig rig = new TimerStartRig(
            ACTIVATED.plus(Duration.ofHours(1)))) {
      rig.starts().answering(input -> after(requested,
          new TimerStartOutcome("fired", "r-x", null)));
      rig.schedule(every(VERSION, TWICE));
      awaitTheFirstRequest(rig);
      rig.current().close(new TimerStartClosing(VERSION, "replaced"));
      rig.current().rearm(every(NEWER, TWICE));
      requested.countDown();
      rig.awaitEnd();

      assertEquals(List.of(firedAt(ONE_PM, VERSION), firedAt(TWO_PM, NEWER)),
          rig.fired());
      assertEquals(List.of(ended(NEWER, "exhausted", 2)), told(log, ENDED));
    }
  }

  @Test
  void theStartThatLeftTheBindingEndsTheTimerWithoutAnOccurrence() {
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        CapturedMeasures measures = new CapturedMeasures();
        TimerStartRig rig = new TimerStartRig()) {
      rig.starts().answering(input -> TimerStartOutcome.unsubscribed());
      rig.schedule(every(VERSION, HOURLY));
      rig.awaitEnd();

      assertEquals(1, rig.fired().size());
      assertEquals(List.of(), told(log, OCCURRED));
      assertEquals(List.of(ended(VERSION, "replaced", 0)), told(log, ENDED));
      assertEquals(List.of(), measures.lines());
    }
  }

  @Test
  void theVersionThatArmedTheStartMeanwhileFiresTheSameOccurrence() {
    CountDownLatch requested = new CountDownLatch(1);
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        TimerStartRig rig = new TimerStartRig(
            ACTIVATED.plus(Duration.ofHours(1)))) {
      rig.starts().answering(input -> input.bindingVersion() == VERSION
          ? after(requested, TimerStartOutcome.unsubscribed())
          : new TimerStartOutcome("fired", "r-1", null));
      rig.schedule(every(VERSION, "R1/PT1H"));
      awaitTheFirstRequest(rig);
      rig.current().rearm(every(NEWER, "R1/PT1H"));
      requested.countDown();
      rig.awaitEnd();

      assertEquals(List.of(firedAt(ONE_PM, VERSION), firedAt(ONE_PM, NEWER)),
          rig.fired());
      assertEquals(List.of(line(NEWER, ONE_PM, "fired", "r-1")),
          told(log, OCCURRED));
      assertEquals(List.of(ended(NEWER, "exhausted", 1)), told(log, ENDED));
    }
  }

  @Test
  void theRepeatedAndTheRefusedOccurrencesAreToldAndCounted() {
    Map<Integer, TimerStartOutcome> outcomes = Map.of(0,
        new TimerStartOutcome("fired", "r-1", null), 1,
        new TimerStartOutcome("repeated", "r-2", null), 2,
        new TimerStartOutcome("refused", null, "version-inactive"));
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        CapturedMeasures measures = new CapturedMeasures();
        TimerStartRig rig = new TimerStartRig()) {
      rig.starts().answering(input -> outcomes.get(input.occurrences()));
      rig.schedule(every(VERSION, THREE_TIMES));
      rig.awaitEnd();

      assertEquals(
          List.of(line(VERSION, ONE_PM, "fired", "r-1"),
              line(VERSION, TWO_PM, "repeated", "r-2")),
          told(log, OCCURRED));
      assertEquals(
          List.of("Ocorrência de Início recusada vínculo=k-buy versão=3 nó=t"
              + " gatilho=timer occurrenceId=" + occurrence(THREE_PM)
              + " resultado=refused motivo=version-inactive processo=p-buy"
              + " versãoDoProcesso=2"),
          told(log, REFUSED));
      assertTrue(log.warnings().stream().allMatch(
          line -> line.getFormattedMessage().startsWith(REFUSED)));
      assertEquals(List.of("fired", "repeated", "refused"),
          resultsIn(measures));
    }
  }

  @Test
  void theFiringThatFailedIsTriedAgainAndToldOnce() {
    try (CapturedLog log = CapturedLog.of(TimerStartReport.class);
        TimerStartRig rig = new TimerStartRig()) {
      rig.starts().answering(input -> {
        if (rig.fired().size() == 1) {
          throw new IllegalStateException("dynamo down");
        }
        return new TimerStartOutcome("fired", "r-1", null);
      });
      rig.schedule(every(VERSION, "R1/PT1H"));
      rig.awaitEnd();

      assertEquals(
          List.of(firedAt(ONE_PM, VERSION), firedAt(ONE_PM, VERSION)),
          rig.fired());
      assertEquals(List.of(line(VERSION, ONE_PM, "fired", "r-1")),
          log.messagesStartingWith(OCCURRED).stream()
              .map(line -> line.replaceFirst(" atraso=\\d+ms$", ""))
              .toList());
    }
  }
}
