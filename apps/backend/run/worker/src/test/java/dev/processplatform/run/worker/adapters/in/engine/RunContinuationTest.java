package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.run.core.domain.model.CorrelationSamples.ORDER;
import static dev.processplatform.run.core.domain.model.CorrelationSamples.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.CaughtByCaller;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunBoundaryTimer;
import dev.processplatform.process.graph.domain.model.RunCollection;
import dev.processplatform.process.graph.domain.model.RunRepetition;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.RunStepTimer;
import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.StepRepetition;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.worker.adapters.in.engine.RunContinuation.ArmedClock;
import dev.processplatform.run.worker.adapters.in.engine.RunContinuation.OpenIncident;
import dev.processplatform.run.worker.adapters.in.engine.RunContinuation.Waiting;
import io.temporal.common.converter.DataConverter;
import io.temporal.common.converter.GlobalDataConverter;

/**
 * O que a execução leva de um histórico para o seguinte, pelo conversor que o
 * worker usa: a ida e a volta, a entrada gravada antes dele e o tamanho.
 */
class RunContinuationTest {

  private static final DataConverter CONVERTER = GlobalDataConverter.get();
  private static final Instant START = Instant.parse("2026-12-24T10:00:00Z");
  private static final Instant DUE = Instant.parse("2026-12-24T12:00:00.125Z");
  private static final Map<String, Object> FILE = Map.of("fileId", "f-1",
      "taskId", "t-1", "name", "nota.pdf", "mediaType", "application/pdf",
      "size", 1200);

  private static RunInput readBack(RunInput sent) {
    return CONVERTER.fromPayload(CONVERTER.toPayload(sent).orElseThrow(),
        RunInput.class, RunInput.class);
  }

  /** O estado com um valor de cada tipo que ele guarda. */
  private static RunState state(Map<String, RunStepData> data) {
    return new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-3", "a", RunToken.State.PENDING),
            new RunToken("token-4", "sub", RunToken.State.SCOPE),
            new RunToken("token-5", "j", RunToken.State.WAITING),
            new RunToken("token-6", "x", RunToken.State.FAILED)),
        9, List.of("s:out", "a:ok"), data,
        new RunStep.Outcome("completed", "Concluído"),
        new RunState.Milestone("aprovado", 2), Map.of("laço", 3),
        Map.of("fe",
            new RunCollection(List.of("a", "b"), 1, Map.of("token-3", 0),
                Arrays.asList(Map.of("valor", 1.5), null), 1,
                new RunRepetition(new StepRepetition(
                    StepRepetition.Mode.PARALLEL, 5,
                    StepRepetition.Origin.LIST, "etapas.a.valor",
                    "repeticao.concluidas >= 1"), 1, true))),
        List.of(value(ORDER, 7.0)),
        List.of(new RunBoundaryTimer("a", "token-3", "aviso",
            new RunTimer(null, null, "R5/PT1H", 2, START))),
        List.of(new RunStepTimer("espera", "token-5",
            new RunTimer(null, "P2D", null, null, START))));
  }

  private static RunState state() {
    return state(Map.of("pedido",
        new RunStepData(
            Map.of("valor", 1200.0, "ok", true, "nome", "Ana", "itens",
                Arrays.asList(1.0, null), "nota", FILE),
            "aprovado", "conferido", Map.of("limite", 10.0))));
  }

  private static RunContinuation continuation(RunState state,
      RunContinuation.Applied applied) {
    return new RunContinuation(4, state, new RunContinuation.Pause(true, true),
        true, new RunContinuation.Counters(1, 2, 3, 4, 5), applied,
        List.of(new Waiting("token-3", "TASK", DUE),
            new Waiting("token-4", "MESSAGE", null),
            new Waiting("token-5", "TIMER", DUE, START)),
        List.of("pedido"),
        List.of(
            new ArmedClock("token-3", "aviso", "a", DUE, START,
                new BoundaryCycleView("R5/PT1H", 2, START.toString()), true),
            new ArmedClock("token-3", "prazo", "a", DUE, START, null, false)),
        new RunContinuation.Incidents(3,
            List.of(new OpenIncident("incident-3", Incident.Cause.TASK_EXPIRED,
                "token-3", "a", true)),
            Map.of("token-3", 2)),
        new RunContinuation.Unchecked(Map.of("pedido", List.of("cnpj")),
            Map.of("fe", List.of("cep"))),
        List.of(new RunView.EscalationView("ATRASO", "Atraso",
            Map.of("dias", 3.0))),
        new RunContinuation.AdHoc(2,
            List.of(new RunContinuation.OpenAdHoc("ad-hoc-2", "Ligar"))));
  }

  private static RunContinuation sample() {
    return continuation(state(),
        new RunContinuation.Applied(List.of("m-1"), List.of("v-1"),
            List.of("s-1"), List.of("d-1"),
            Map.of("k-1", new MessageVerdict.Accepted(List.of("valor"))),
            true));
  }

  private static RunInput continued(RunContinuation carried) {
    return WorkflowRig.input("r-1", List.of("aprovado")).continuedWith(carried);
  }

  @Test
  void theContinuationCrossesTheHistoryAsItWas() {
    RunInput sent = continued(sample());

    assertEquals(sent, readBack(sent));
  }

  /**
   * WHY: o campo novo que ficasse de fora do exemplo passaria sem prova; aqui
   * ele falha até ganhar um valor.
   */
  @Test
  void theSampleFillsEachPartOfTheContinuation()
      throws ReflectiveOperationException {
    assertFilled(sample());
    assertFilled(sample().state());
    assertFilled(sample().applied());
    assertFilled(sample().incidents());
    assertFilled(sample().unchecked());
    assertFilled(sample().adHoc());
  }

  /** NOTE: o histórico que recomeçou antes das avulsas não as traz. */
  @Test
  void theContinuationWithoutAdHocActivitiesStartsWithNone() {
    RunContinuation written = sample();
    RunContinuation before = new RunContinuation(written.number(),
        written.state(), written.pause(), written.parking(),
        written.counters(), written.applied(), written.waiting(),
        written.compensable(), written.clocks(), written.incidents(),
        written.unchecked(), written.thrown(), null);

    assertEquals(new RunContinuation.AdHoc(0, List.of()), before.adHoc());
  }

  private static void assertFilled(Record sample)
      throws ReflectiveOperationException {
    for (RecordComponent component : sample.getClass()
        .getRecordComponents()) {
      Object found = component.getAccessor().invoke(sample);
      assertNotNull(found, component.getName());
      if (found instanceof Collection<?> items) {
        assertFalse(items.isEmpty(), component.getName());
      }
      if (found instanceof Map<?, ?> entries) {
        assertFalse(entries.isEmpty(), component.getName());
      }
    }
  }

  @Test
  void theRunThatNeverArchivedIsWrittenAsBefore() {
    String written = CONVERTER
        .toPayload(new RunContinuation.Applied(List.of(), List.of(), List.of(),
            List.of(), Map.of(), false))
        .orElseThrow().getData().toStringUtf8();

    assertFalse(written.contains("archived"));
  }

  @Test
  void theInputOfTheFirstHistoryIsWrittenAsBefore() {
    RunInput first = WorkflowRig.input("r-1", List.of("aprovado"));

    String written = CONVERTER.toPayload(first).orElseThrow().getData()
        .toStringUtf8();

    assertFalse(written.contains("continuation"));
    assertNull(readBack(first).continuation());
  }

  @Test
  void theNextInputKeepsTheRunAndLeavesTheMigrationBehind() {
    RunInput migrated = new RunInput("w-1", "r-1", "p-buy", 2,
        List.of("aprovado"), "evt-1", "corr-1", "p-ana", 1, "p-bia",
        new ResumeEntry("a", "token-7", 8, List.of(), Map.of(), Map.of(), null,
            null, null, Map.of(), List.of(), null, List.of()),
        CaughtByCaller.NONE);

    RunInput next = migrated.continuedWith(sample());

    assertEquals(new RunInput("w-1", "r-1", "p-buy", 2, List.of("aprovado"),
        "evt-1", "corr-1", "p-ana", 1, "p-bia", null, CaughtByCaller.NONE,
        sample()), next);
  }

  @Test
  void theNextInputKeepsTheInputsOfTheCallAndLeavesTheStartBehind() {
    RunInput called = WorkflowRig.input("r-1", List.of())
        .calledWith(new RunStepData(Map.of(), null, null,
            Map.of("pedido", 7.0)))
        .startingAt(new StartInput("avulso", null, Map.of()));

    RunInput next = called.continuedWith(sample());

    assertEquals(Map.of("pedido", 7.0), next.inputs());
    assertNull(next.start());
  }

  private static List<String> ids(String prefix, int count) {
    return IntStream.range(0, count).mapToObj(
        number -> prefix + "-0f8fad5b-d9cb-469f-a165-" + (100_000 + number))
        .toList();
  }

  private static RunContinuation.Applied fullOf(int count) {
    MessageVerdict.Accepted accepted = new MessageVerdict.Accepted(
        List.of("valor"));
    return new RunContinuation.Applied(ids("marco", count),
        ids("vaga", count), ids("sinal", count), ids("pedido", count),
        ids("mensagem", count).stream()
            .collect(Collectors.toMap(id -> id,
                id -> accepted)),
        true);
  }

  /**
   * NOTE: a projeção grava os valores das etapas num item de até 400 KB (ADR
   * 0041), e por isso a execução não chega a guardar mais do que isso.
   */
  @Test
  void theLargestStateThatTheProjectionKeepsFitsInTheNextInput() {
    Map<String, Object> values = IntStream.range(0, 2_000).boxed()
        .collect(Collectors.toMap(row -> "linha" + row,
            row -> "x".repeat(200)));
    RunState largest = state(Map.of("pedido",
        new RunStepData(values, "aprovado", "conferido", Map.of())));

    RunInput next = continued(
        continuation(largest, fullOf(ContinuationDraft.KEPT)));

    assertTrue(HistoryRenewal.sizeOf(next) > 400_000);
    assertTrue(HistoryRenewal.fits(next),
        () -> "bytes: " + HistoryRenewal.sizeOf(next));
  }

  @Test
  void theStateThatWouldEndTheRunDoesNotFit() {
    RunState beyond = state(Map.of("pedido",
        new RunStepData(
            Map.of("texto", "x".repeat(HistoryRenewal.LARGEST_INPUT)),
            "aprovado", "conferido", Map.of())));

    assertFalse(HistoryRenewal
        .fits(continued(continuation(beyond, fullOf(1)))));
  }
}
