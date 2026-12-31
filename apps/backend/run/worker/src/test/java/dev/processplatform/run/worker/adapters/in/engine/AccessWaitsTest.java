package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.out.rest.AccessApi;
import dev.processplatform.run.worker.adapters.out.rest.FakeAccess;
import io.temporal.failure.ApplicationFailure;

/**
 * A linha que o worker repete enquanto há execuções à espera do {@code access},
 * para o alerta não se apagar com a etapa ainda parada.
 */
class AccessWaitsTest {

  private static final String WAITING = "Access unavailable";
  private static final Duration ATTEMPT = Duration.ofMinutes(1);
  private static final DirectoryLookup LOOKUP = new DirectoryLookup("w-1",
      "r-1", "corr-1", List.of());

  private final CapturedLog log = CapturedLog
      .of("dev.processplatform.run.worker");
  private final TickingClock clock = new TickingClock();
  private final AccessWaits waits = new AccessWaits(clock);

  @AfterEach
  void release() {
    log.close();
  }

  private void unansweredEveryMinute(int minutes, String... runs) {
    for (int minute = 0; minute < minutes; minute++) {
      for (String run : runs) {
        waits.unanswered(run, "503");
      }
      clock.advance(ATTEMPT);
    }
  }

  private List<String> lines() {
    return log.messagesStartingWith(WAITING);
  }

  @Test
  void staysQuietBeforeFourMinutesOfWaiting() {
    unansweredEveryMinute(4, "r-1");

    assertEquals(List.of(), lines());
  }

  @Test
  void repeatsTheLineAtMostOnceEveryFourMinutes() {
    unansweredEveryMinute(13, "r-1");

    assertEquals(3, lines().size(), () -> log.messages().toString());
  }

  @Test
  void tellsHowManyRunsAreWaiting() {
    unansweredEveryMinute(5, "r-1", "r-2");

    assertEquals(1, lines().size(), () -> log.messages().toString());
    assertTrue(lines().getFirst().contains("waitingRuns=2"), lines()::getFirst);
  }

  @Test
  void leavesOutTheRunThatWasAnswered() {
    unansweredEveryMinute(2, "r-1", "r-2");
    waits.answered("r-2");

    unansweredEveryMinute(3, "r-1");

    assertTrue(lines().getFirst().contains("waitingRuns=1"), lines()::getFirst);
  }

  // NOTE: a execução cancelada não avisa que saiu; ela só deixa de tentar.
  @Test
  void leavesOutTheRunThatStoppedAsking() {
    unansweredEveryMinute(1, "r-1", "r-2");

    unansweredEveryMinute(9, "r-1");

    assertTrue(lines().getLast().contains("waitingRuns=1"), lines()::getLast);
  }

  @Test
  void startsOverAfterTheLastRunLeaves() {
    unansweredEveryMinute(5, "r-1");
    waits.answered("r-1");
    clock.advance(Duration.ofMinutes(30));

    unansweredEveryMinute(4, "r-2");

    assertEquals(1, lines().size(), () -> log.messages().toString());
  }

  private void askEveryMinute(int minutes, DirectoryLookup lookup) {
    FakeAccess access = new FakeAccess();
    access.goDown();
    EngineActivities activities = new EngineActivities(null, null, null, null,
        null, null,
        new CandidateLookups(new AccessApi(access, null), waits), null, null);
    for (int minute = 0; minute < minutes; minute++) {
      assertThrows(ApplicationFailure.class,
          () -> activities.resolveCandidates(lookup));
      clock.advance(ATTEMPT);
    }
  }

  @Test
  void countsTheRunThatTheWorkflowDecidedToHoldWaiting() {
    askEveryMinute(5, LOOKUP.whileWaiting());

    assertEquals(1, lines().size(), () -> log.messages().toString());
  }

  // WHY: a execução de histórico antigo tenta, desiste e abre a etapa.
  @Test
  void leavesOutTheRunThatGivesUpInsteadOfWaiting() {
    askEveryMinute(5, LOOKUP);

    assertEquals(List.of(), lines());
  }

  private static final class TickingClock extends Clock {

    private Instant now = Instant.parse("2026-12-30T12:00:00Z");

    void advance(Duration step) {
      now = now.plus(step);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
