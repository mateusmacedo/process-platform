package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.FillSamples;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.FillSource;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionChange;
import dev.processplatform.assistance.core.domain.model.SuggestionChanges;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.port.out.ChangedSuggestions;
import io.smallrye.mutiny.Uni;

/** Quem alcança a sugestão de preenchimento, na leitura e na resposta. */
class FillPermissionTest {

  private final Scenario scenario = new Scenario();

  @Test
  void hidesItFromAnotherPersonEvenWithTheReadingOfSuggestions() {
    Suggestion pending = seeded(scenario);
    scenario.grants.allow(Scenario.WORKSPACE, AssistancePermission.values())
        .actAs(FakeGrants.BRUNO);

    assertRefused(AssistanceError.Code.NOT_FOUND, pending);
  }

  @Test
  void showsItToTheAuthorWhoMayNotReadProcesses() {
    Suggestion pending = seeded(scenario);
    scenario.grants.allow(Scenario.WORKSPACE,
        AssistancePermission.COMPLETE_TASKS, AssistancePermission.READ_TASKS);

    assertEquals(pending, awaitResult(read(pending)));
  }

  @Test
  void refusesTheAuthorWhoNoLongerReadsTasks() {
    Suggestion pending = seeded(scenario);
    scenario.grants.allow(Scenario.WORKSPACE,
        AssistancePermission.COMPLETE_TASKS);

    assertRefused(AssistanceError.Code.FORBIDDEN, pending);
  }

  @Test
  void listsTheChangeOfTheFillOnlyToTheAuthor() {
    SuggestionChange mine = change("mine", true);
    SuggestionChange others = change("others", false);
    ChangedSuggestions changed = (workspace, cursor) -> Uni.createFrom()
        .item(new SuggestionChanges(List.of(mine, others), "next", false));
    scenario.grants.allow(Scenario.WORKSPACE, AssistancePermission.values());

    SuggestionChanges page = awaitResult(
        new ListSuggestionChanges(scenario.grants, changed).execute(
            new ListSuggestionChanges.Command(Scenario.WORKSPACE,
                Optional.empty())));

    assertEquals(List.of(mine), page.changes());
  }

  @Test
  void answersForWhoCompletesAndReadsTasksWithoutReadingProcesses() {
    AnswerBench bench = new AnswerBench();
    Suggestion pending = seeded(bench.scenario);
    bench.permissions.answer(FakePermissions.granted(
        AssistancePermission.COMPLETE_TASKS, AssistancePermission.READ_TASKS,
        AssistancePermission.READ_BOARDS));

    bench.answer(pending.id());

    assertFalse(bench.model.requests().isEmpty());
  }

  @Test
  void answersWithoutTheReadingOfBoardsWhenNoSourceIsOfTheCard() {
    AnswerBench bench = new AnswerBench();
    Suggestion pending = FillSamples.pending(Scenario.WORKSPACE,
        FakeGrants.ANA, "", withoutTheCard(), Scenario.NOW);
    bench.scenario.store.seed(pending);
    bench.permissions.answer(FakePermissions.granted(
        AssistancePermission.COMPLETE_TASKS, AssistancePermission.READ_TASKS));

    bench.answer(pending.id());

    assertFalse(bench.model.requests().isEmpty());
  }

  @Test
  void stopsForWhoLostTheReadingOfTheCardThatIsASource() {
    AnswerBench bench = new AnswerBench();
    Suggestion pending = seeded(bench.scenario);
    bench.permissions.answer(FakePermissions.granted(
        AssistancePermission.COMPLETE_TASKS, AssistancePermission.READ_TASKS));

    bench.answer(pending.id());

    assertTrue(bench.model.requests().isEmpty());
    assertEquals(SuggestionFailure.PERMISSION_REVOKED,
        bench.stored(pending).failure());
  }

  @Test
  void letsNobodyButTheAuthorEndIt() {
    Suggestion pending = seeded(scenario);
    scenario.grants.allow(Scenario.WORKSPACE, AssistancePermission.values());
    WorkspaceGrants manager = awaitResult(scenario.grants
        .actAs(FakeGrants.BRUNO).in(Scenario.WORKSPACE));
    WorkspaceGrants author = awaitResult(scenario.grants
        .actAs(FakeGrants.ANA).in(Scenario.WORKSPACE));

    AssistanceError refused = assertThrows(AssistanceError.class,
        () -> pending.requireCancellableBy(manager));

    assertEquals(AssistanceError.Code.NOT_FOUND, refused.code());
    assertDoesNotThrow(() -> pending.requireCancellableBy(author));
  }

  @Test
  void stopsForWhoLostTheReadingOfTasks() {
    AnswerBench bench = new AnswerBench();
    Suggestion pending = seeded(bench.scenario);
    bench.permissions.answer(FakePermissions.granted(
        AssistancePermission.READ_PROCESSES,
        AssistancePermission.COMPLETE_TASKS));

    bench.answer(pending.id());

    assertTrue(bench.model.requests().isEmpty());
    assertEquals(SuggestionFailure.PERMISSION_REVOKED,
        bench.stored(pending).failure());
  }

  private static List<FillSource> withoutTheCard() {
    return FillSamples.sources().stream()
        .filter(source -> source.kind() != FillSource.Kind.CARD).toList();
  }

  private static Suggestion seeded(Scenario target) {
    Suggestion pending = FillSamples.pending(Scenario.WORKSPACE,
        FakeGrants.ANA, "", Scenario.NOW);
    target.store.seed(pending);
    return pending;
  }

  private static SuggestionChange change(String id, boolean ofAna) {
    return new SuggestionChange(new SuggestionId(id),
        ofAna ? FakeGrants.ANA : FakeGrants.BRUNO, SuggestionIntent.FILL_FIELD,
        1);
  }

  private Uni<Suggestion> read(Suggestion suggestion) {
    return new ReadSuggestion(scenario.grants, scenario.store, scenario.store,
        scenario.clock).execute(
            new ReadSuggestion.Command(Scenario.WORKSPACE,
                suggestion.id()));
  }

  private void assertRefused(AssistanceError.Code expected,
      Suggestion suggestion) {
    var reading = read(suggestion);
    AssistanceError error = assertThrows(AssistanceError.class,
        () -> awaitResult(reading));

    assertEquals(expected, error.code());
  }
}
