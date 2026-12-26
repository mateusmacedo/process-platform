package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.InterpreterEffect.CandidatesUnresolved;
import dev.processplatform.run.core.domain.model.InterpreterEffect.Finished;

/** O que faltou aos candidatos da tarefa, na linha do tempo da execução. */
class ProcessRunCandidatesTest {

  private static final List<CandidateGap> GAPS = List
      .of(new CandidateGap(1, TaskCandidate.Kind.POSITION,
          CandidateGap.Reason.NO_MEMBER));
  private static final CandidatesUnresolved UNRESOLVED = new CandidatesUnresolved(
      new ActivationId("token-1"), "h", "Conferir", GAPS);

  @Test
  void theGapsGoToTheTimelineWithoutChangingTheRun() {
    ProcessRun run = activeRun();

    Change<ProcessRun> change = run.project(UNRESOLVED, bySystem("evt-1"));

    assertSame(run, change.state());
    assertEquals(
        List.of(new RunFact.CandidatesUnresolved(
            occurrence("system", "evt-1"), "token-1", "h", "Conferir", GAPS)),
        change.facts());
  }

  @Test
  void theClosedRunDoesNotRecordThem() {
    ProcessRun closed = activeRun().project(
        new Finished(new Outcome(Outcome.Kind.COMPLETED, "Fim")),
        bySystem("evt-1")).state();

    assertEquals(List.of(),
        closed.project(UNRESOLVED, bySystem("evt-2")).facts());
  }

  @Test
  void thePositionStartsAtOne() {
    assertThrows(IllegalArgumentException.class,
        () -> new CandidateGap(0, TaskCandidate.Kind.PERSON,
            CandidateGap.Reason.OVER_LIMIT));
  }
}
