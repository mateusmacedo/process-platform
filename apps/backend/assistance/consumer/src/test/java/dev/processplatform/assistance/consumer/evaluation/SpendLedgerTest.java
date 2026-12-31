package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.assistance.consumer.config.EvaluationWiring;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Multi;

class SpendLedgerTest {

  private static final long RESERVED = 1_000;
  private static final long REAL_COST = 700;
  private static final Optional<String> WITHOUT_PRICE = Optional
      .of("uma volta de m em B-01 terminou sem custo informado");

  @TempDir
  Path folder;

  @Test
  void refusesARunWithoutTheLedger() {
    Path absent = folder.resolve("spend.json");

    assertThrows(SpendRefused.class, () -> SpendLedger.open(absent));
    assertFalse(Files.exists(absent));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "{", "{}", "{\"turns\":null}",
      "{\"turns\":[{}]}", "{\"turns\":[]} resto",
      "{\"turns\":[{\"at\":\"a\",\"model\":\"m\",\"caseId\":\"c\",\"reservedMicros\":-1}]}"})
  void refusesALedgerItCannotRead(String content) {
    Path ledger = written(content);

    assertThrows(SpendRefused.class, () -> SpendLedger.open(ledger));
  }

  @Test
  void refusesALedgerAnotherRunIsHolding() {
    Path ledger = empty();

    try (SpendLedger held = SpendLedger.open(ledger)) {
      assertThrows(SpendRefused.class, () -> SpendLedger.open(ledger));
    }
  }

  @Test
  void acceptsAReservationThatReachesTheCeilingExactly() {
    try (SpendLedger ledger = SpendLedger.open(empty())) {
      assertTrue(ledger.reserve("m", "c", SpendLedger.CEILING_MICROS)
          .isPresent());
      assertTrue(ledger.reserve("m", "c", 1).isEmpty());
      assertEquals(SpendLedger.CEILING_MICROS, ledger.totalMicros());
    }
  }

  @Test
  void addsUpAcrossRuns() {
    Path file = empty();
    try (SpendLedger first = SpendLedger.open(file)) {
      first.settle(first.reserve("m", "c", RESERVED).getAsInt(), REAL_COST);
    }
    try (SpendLedger second = SpendLedger.open(file)) {
      second.reserve("m", "c", RESERVED);

      assertEquals(REAL_COST + RESERVED, second.totalMicros());
    }
  }

  @Test
  void writesTheReservationBeforeTheTurnIsSent() {
    Path file = empty();
    List<String> seenWhenSending = new ArrayList<>();

    run(file, request -> {
      seenWhenSending.add(read(file));
      return null;
    });

    assertTrue(seenWhenSending.get(0).contains("\"reservedMicros\": 1000"),
        seenWhenSending.get(0));
  }

  @Test
  void chargesTheRealCostOfAFinishedTurn() {
    Path file = empty();

    Run run = run(file, request -> null);

    assertTrue(run.sent() > 0);
    assertEquals(run.sent() * REAL_COST, total(file));
    assertEquals(Optional.empty(), run.stopped());
  }

  @Test
  void stopsTheModelAndKeepsTheReservationOfATurnWithoutAPrice() {
    Path file = empty();

    Run run = run(file,
        request -> Multi.createFrom().item(new InferenceEvent.TurnEnded(
            TurnStatus.UNAVAILABLE, InferenceUsage.NONE, Duration.ZERO)));

    assertTrue(run.sent() > 0);
    assertEquals(run.sent() * RESERVED, total(file));
    assertEquals(WITHOUT_PRICE, run.stopped());
  }

  @Test
  void stopsTheModelWhenTheTurnBreaks() {
    Path file = empty();

    Run run = run(file, request -> Multi.createFrom()
        .failure(new IllegalStateException("quebrou")));

    assertTrue(run.sent() > 0);
    assertEquals(run.sent() * RESERVED, total(file));
    assertEquals(WITHOUT_PRICE, run.stopped());
  }

  @Test
  void keepsTheWholeReservationOfATurnThatNeverEnds() {
    Path file = empty();

    Run run = run(file,
        request -> Multi.createFrom().<InferenceEvent>empty());

    assertTrue(run.sent() > 0);
    assertEquals(run.sent() * RESERVED, total(file));
    assertEquals(WITHOUT_PRICE, run.stopped());
  }

  @Test
  void doesNotSendATurnThatWouldPassTheCeiling() {
    Path file = written("{\"turns\":[{\"at\":\"a\",\"model\":\"m\","
        + "\"caseId\":\"c\",\"reservedMicros\":19999999}]}");

    Run run = run(file, request -> null);

    assertEquals(0, run.sent());
    assertEquals(Optional.of("o livro-caixa recusou uma volta de m"),
        run.stopped());
    assertEquals("spend_limit_reached", run.status());
    assertEquals(19_999_999, total(file));
  }

  private record Run(int sent, Optional<String> stopped, String status) {
  }

  private interface Behaviour {

    /** A resposta da volta, ou nulo para a do roteiro do caso. */
    Multi<InferenceEvent> answer(TurnRequest request);
  }

  private static Run run(Path file, Behaviour behaviour) {
    EvaluationCase evaluated = EvaluationCases.all().stream()
        .filter(candidate -> candidate.id().equals("B-01")).findFirst()
        .orElseThrow();
    TurnInference script = EvaluationCasesTest.scripted(evaluated);
    List<TurnRequest> sent = new ArrayList<>();
    TurnInference priced = new TurnInference() {
      @Override
      public Multi<InferenceEvent> turn(TurnRequest request) {
        sent.add(request);
        Multi<InferenceEvent> own = behaviour.answer(request);
        return own != null
            ? own
            : script.turn(request).map(SpendLedgerTest::charged);
      }

      @Override
      public long maxCostMicros(TurnRequest request) {
        return RESERVED;
      }
    };
    try (SpendLedger ledger = SpendLedger.open(file)) {
      LedgerReservations reservations = new LedgerReservations(ledger, "m",
          evaluated.id());
      EvaluationRun.Answer answer = EvaluationRun.answer(evaluated,
          InferenceProvider.ANTHROPIC, priced, reservations,
          EvaluationWiring.limits());
      return new Run(sent.size(), reservations.stopReason(),
          answer.outcome().status());
    }
  }

  private static InferenceEvent charged(InferenceEvent event) {
    if (event instanceof InferenceEvent.TurnEnded ended) {
      return new InferenceEvent.TurnEnded(ended.status(),
          new InferenceUsage("m", 10, 5, REAL_COST), Duration.ZERO);
    }
    return event;
  }

  private static long total(Path file) {
    try (SpendLedger ledger = SpendLedger.open(file)) {
      return ledger.totalMicros();
    }
  }

  private Path empty() {
    return written("{\"turns\":[]}");
  }

  private Path written(String content) {
    try {
      return Files.writeString(folder.resolve("spend.json"), content);
    } catch (IOException failed) {
      throw new UncheckedIOException(failed);
    }
  }

  private static String read(Path file) {
    try {
      return Files.readString(file);
    } catch (IOException failed) {
      throw new UncheckedIOException(failed);
    }
  }
}
