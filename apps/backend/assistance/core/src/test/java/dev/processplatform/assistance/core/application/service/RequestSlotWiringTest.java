package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.application.service.ScriptedTurns.completed;
import static dev.processplatform.assistance.core.application.service.ScriptedTurns.deliver;
import static dev.processplatform.assistance.core.application.service.ScriptedTurns.ended;
import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.domain.model.Parts;
import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.model.WorkspaceClosure;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;
import io.smallrye.mutiny.Uni;

class RequestSlotWiringTest {

  private final AnswerBench bench = new AnswerBench();
  private final Scenario scenario = bench.scenario;

  @Test
  void takesASlotThatLastsAsLongAsTheDeadlineOfTheRequest() {
    Suggestion accepted = request("k-1");

    assertEquals(Map.of(accepted.id(), accepted.deadline()),
        slots());
  }

  @Test
  void refusesTheFourthRequestWithoutStoringOrQueueing() {
    request("k-1");
    request("k-2");
    request("k-3");

    assertRefused("k-4");

    assertEquals(3, scenario.store.count());
    assertEquals(3, scenario.store.sent().size());
    assertEquals(3, slots().size());
  }

  @Test
  void acceptsTheRepetitionOfARequestWithEverySlotTaken() {
    Suggestion first = request("k-1");
    request("k-2");
    request("k-3");

    assertEquals(first, request("k-1"));
    assertEquals(3, slots().size());
  }

  @Test
  void takesNoSlotForARequestThatTheSpendLimitRefuses() {
    scenario.store.spend(Scenario.WORKSPACE, InMemoryAssistance.LIMIT_MICROS,
        Scenario.NOW);

    assertThrows(AssistanceError.class, () -> request("k-1"));

    assertTrue(slots().isEmpty());
  }

  @Test
  void keepsNoSlotWhenTheSuggestionCannotBeStored() {
    RequestSuggestion failing = requesting(new RefusingCreation());

    var command = command("k-1");

    assertThrows(AssistanceError.class,
        () -> awaitResult(failing.execute(command)));

    assertTrue(slots().isEmpty());
  }

  @Test
  void freesTheSlotWhenThePersonCancels() {
    Suggestion accepted = request("k-1");
    assertEquals(1, slots().size());

    cancel(accepted.id());

    assertTrue(slots().isEmpty());
  }

  @Test
  void keepsTheCancellationWhenTheSlotCannotBeFreed() {
    Suggestion accepted = request("k-1");
    scenario.openRequests.breakSaves(new IllegalStateException("fora do ar"));

    cancel(accepted.id());

    assertEquals(SuggestionStatus.CANCELLED, bench.stored(accepted).status());
    assertEquals(1, scenario.openRequests.keptUntilDeadline().size());
  }

  @Test
  void freesTheSlotOfTheOwnerWhenAnotherPersonCancels() {
    Suggestion accepted = request("k-1");
    assertEquals(1, slots().size());
    scenario.grants.allow(Scenario.WORKSPACE,
        AssistancePermission.READ_SUGGESTIONS,
        AssistancePermission.MANAGE_SUGGESTIONS,
        AssistancePermission.UPDATE_PROCESSES).actAs(FakeGrants.BRUNO);

    cancel(accepted.id());

    assertTrue(slots().isEmpty());
  }

  @Test
  void freesTheSlotWhenTheProposalIsReady() {
    Suggestion accepted = request("k-1");
    assertEquals(1, slots().size());
    bench.tools.holding("good", Parts.comparison("valor", "5000"));
    bench.model.then(deliver("good"), completed()).then(completed());

    bench.answer(accepted.id());

    assertEquals(SuggestionStatus.READY, bench.stored(accepted).status());
    assertTrue(slots().isEmpty());
  }

  @Test
  void freesTheSlotWhenTheAnswerFails() {
    Suggestion accepted = request("k-1");
    assertEquals(1, slots().size());
    bench.model
        .then(ended(TurnStatus.REFUSED, InferenceUsage.NONE));

    bench.answer(accepted.id());

    assertEquals(SuggestionStatus.FAILED, bench.stored(accepted).status());
    assertTrue(slots().isEmpty());
  }

  @Test
  void freesTheSlotWhenTheDeadlinePassedBeforeTheAnswer() {
    Suggestion accepted = request("k-1");
    assertEquals(1, slots().size());
    scenario.clock.advance(Duration.ofMinutes(3));

    bench.answer(accepted.id());

    assertEquals(SuggestionFailure.TIMED_OUT,
        bench.stored(accepted).failure());
    assertTrue(slots().isEmpty());
  }

  @Test
  void acceptsANewRequestAfterTheOthersExpired() {
    request("k-1");
    request("k-2");
    request("k-3");
    scenario.clock.advance(Duration.ofMinutes(2));

    Suggestion fourth = request("k-4");

    assertEquals(Set.of(fourth.id()), slots().keySet());
  }

  @Test
  void endsWithoutCallingTheProviderWhenTheWorkspaceWasDeleted() {
    Suggestion accepted = request("k-1");
    awaitResult(scenario.closures.markClosed(
        new WorkspaceClosure(Scenario.WORKSPACE, "e-1", Scenario.NOW)));

    bench.answer(accepted.id());

    assertTrue(bench.model.requests().isEmpty());
    assertTrue(bench.reservations.all().isEmpty());
    assertEquals(SuggestionFailure.WORKSPACE_DELETED,
        bench.stored(accepted).failure());
    assertEquals(List.of(accepted.id()), scenario.store.sent());
  }

  private Map<SuggestionId, Instant> slots() {
    return scenario.openRequests.deadlines(Scenario.WORKSPACE, FakeGrants.ANA);
  }

  private RequestSuggestion requesting(Suggestions suggestions) {
    return new RequestSuggestion(scenario.grants,
        new RequestSuggestion.Ports(scenario.store, scenario.drafts,
            suggestions, scenario.store, scenario.store,
            scenario.openRequests),
        Scenario.LIMITS, scenario.clock);
  }

  private static RequestSuggestion.Command command(String key) {
    return new RequestSuggestion.Command(Scenario.WORKSPACE,
        new IdempotencyKey(key), "hash-" + key,
        Scenario.branchRequest("Acima de R$ 5.000"), null);
  }

  private Suggestion request(String key) {
    return awaitResult(requesting(scenario.store).execute(command(key)));
  }

  private void assertRefused(String key) {
    AssistanceError refused = assertThrows(AssistanceError.class,
        () -> request(key));

    assertEquals(AssistanceError.Code.TOO_MANY_SUGGESTIONS, refused.code());
  }

  private void cancel(SuggestionId id) {
    awaitResult(new CancelSuggestion(scenario.grants, scenario.store,
        scenario.store, scenario.openRequests, scenario.clock)
        .execute(new CancelSuggestion.Command(Scenario.WORKSPACE, id)));
  }

  /** A gravação da sugestão que a tabela recusa com um erro do domínio. */
  private final class RefusingCreation implements Suggestions {

    @Override
    public Uni<Suggestion> find(
        WorkspaceId workspace,
        SuggestionId id) {
      return scenario.store.find(workspace, id);
    }

    @Override
    public Uni<Boolean> create(Suggestion suggestion) {
      return Uni.createFrom()
          .failure(AssistanceError.notFound());
    }

    @Override
    public Uni<Boolean> claim(Suggestion attempted) {
      return scenario.store.claim(attempted);
    }

    @Override
    public Uni<Boolean> conclude(Suggestion concluded) {
      return scenario.store.conclude(concluded);
    }

    @Override
    public Uni<Boolean> concludeAttempt(Suggestion concluded) {
      return scenario.store.concludeAttempt(concluded);
    }

    @Override
    public Uni<Void> discardParts(WorkspaceId workspace, SuggestionId id) {
      return scenario.store.discardParts(workspace, id);
    }
  }
}
