package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.application.service.ScriptedTurns.completed;
import static dev.processplatform.assistance.core.application.service.ScriptedTurns.deliver;
import static dev.processplatform.assistance.core.application.service.ScriptedTurns.ended;
import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.domain.model.Parts;
import dev.processplatform.assistance.core.RecordTooLarge;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionReport;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;
import io.smallrye.mutiny.Uni;

class AnswerStorageTest {

  private final AnswerBench bench = new AnswerBench();
  private final Suggestion pending = bench.scenario.pending();

  @Test
  void failsTheSuggestionWhoseProposalDoesNotFitInTheRecord() {
    bench.tools.holding("good", Parts.comparison("valor", "5000"));
    bench.model.then(deliver("good"), completed()).then(completed());

    awaitResult(bench.useCase(new TooSmallForAProposal())
        .execute(AnswerBench.command(pending.id())));

    assertEquals(SuggestionFailure.RECORD_TOO_LARGE,
        bench.stored(pending).failure());
  }

  @Test
  void reportsWhatTheCallsCostAboveTheReservation() {
    InferenceUsage above = new InferenceUsage("modelo-1", 900, 100,
        ScriptedTurns.CEILING + 2_000);
    bench.tools.holding("good", Parts.comparison("valor", "5000"));
    bench.model.then(deliver("good"), ended(TurnStatus.COMPLETED, above))
        .then(completed());

    SuggestionReport report = bench.answer(pending.id());

    assertEquals(2_000, report.overrunMicros());
  }

  private final class TooSmallForAProposal implements Suggestions {

    @Override
    public Uni<Suggestion> find(WorkspaceId workspace, SuggestionId id) {
      return bench.scenario.store.find(workspace, id);
    }

    @Override
    public Uni<Boolean> create(Suggestion suggestion) {
      return bench.scenario.store.create(suggestion);
    }

    @Override
    public Uni<Boolean> claim(Suggestion attempted) {
      return bench.scenario.store.claim(attempted);
    }

    @Override
    public Uni<Boolean> conclude(Suggestion concluded) {
      return bench.scenario.store.conclude(concluded);
    }

    @Override
    public Uni<Boolean> concludeAttempt(Suggestion concluded) {
      return concluded.status() == SuggestionStatus.READY
          ? Uni.createFrom().failure(new RecordTooLarge("passa de 400 KB"))
          : bench.scenario.store.concludeAttempt(concluded);
    }

    @Override
    public Uni<Void> discardParts(WorkspaceId workspace, SuggestionId id) {
      return bench.scenario.store.discardParts(workspace, id);
    }
  }
}
