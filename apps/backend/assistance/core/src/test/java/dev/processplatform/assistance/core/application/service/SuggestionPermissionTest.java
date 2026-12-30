package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.CancellationReport;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** O alcance das permissões sobre a sugestão de outra pessoa. */
class SuggestionPermissionTest {

  private static final String READ = "suggestions:read";
  private static final String MANAGE = "suggestions:manage";

  private final Scenario scenario = new Scenario();
  private final ReadSuggestion read = new ReadSuggestion(scenario.grants,
      scenario.store, scenario.store, scenario.clock);
  private final CancelSuggestion cancel = new CancelSuggestion(scenario.grants,
      scenario.store, scenario.store, scenario.openRequests, scenario.clock);

  @Test
  void whoMaySeeReadsTheSuggestionOfAnotherPerson() {
    Suggestion pending = scenario.pending();
    actAsBruno(AssistancePermission.UPDATE_PROCESSES, permission(READ));

    Suggestion seen = assertDoesNotThrow(
        () -> awaitResult(reading(Scenario.WORKSPACE, pending)));

    assertEquals(pending, seen);
  }

  @Test
  void whoOnlySeesDoesNotCancelTheSuggestionOfAnotherPerson() {
    Suggestion pending = scenario.pending();
    actAsBruno(AssistancePermission.UPDATE_PROCESSES, permission(READ));

    assertHidden(cancelling(Scenario.WORKSPACE, pending));
    assertStillPending(pending);
  }

  @Test
  void whoOnlyManagesNeitherReadsNorCancelsTheSuggestionOfAnotherPerson() {
    Suggestion pending = scenario.pending();
    actAsBruno(AssistancePermission.UPDATE_PROCESSES, permission(MANAGE));

    assertHidden(reading(Scenario.WORKSPACE, pending));
    assertHidden(cancelling(Scenario.WORKSPACE, pending));
    assertStillPending(pending);
  }

  @Test
  void whoMaySeeAndManageCancelsTheSuggestionOfAnotherPerson() {
    Suggestion pending = scenario.pending();
    actAsBruno(AssistancePermission.UPDATE_PROCESSES, permission(READ),
        permission(MANAGE));

    CancellationReport report = assertDoesNotThrow(
        () -> awaitResult(cancelling(Scenario.WORKSPACE, pending)));

    assertEquals(SuggestionStatus.CANCELLED, report.suggestion().status());
    assertEquals(FakeGrants.BRUNO, report.cancelledBy());
    assertTrue(report.cancelledByAnotherPerson());
    assertNull(scenario.store.stored(Scenario.WORKSPACE, pending.id())
        .material());
  }

  @Test
  void bothPermissionsNeverReachTheSuggestionOfAnotherWorkspace() {
    Suggestion pending = scenario.pending();
    scenario.store.seed(Scenario.enabled(Scenario.OTHER_WORKSPACE));
    scenario.grants.allow(Scenario.OTHER_WORKSPACE,
        AssistancePermission.UPDATE_PROCESSES, permission(READ),
        permission(MANAGE));
    actAsBruno(AssistancePermission.UPDATE_PROCESSES);

    assertHidden(reading(Scenario.OTHER_WORKSPACE, pending));
    assertHidden(cancelling(Scenario.OTHER_WORKSPACE, pending));
    assertHidden(reading(Scenario.WORKSPACE, pending));
    assertStillPending(pending);
  }

  @Test
  void bothPermissionsDoNotReplaceThePermissionOfTheIntent() {
    Suggestion pending = scenario.pending();
    actAsBruno(AssistancePermission.CREATE_PROCESSES, permission(READ),
        permission(MANAGE));

    assertHidden(reading(Scenario.WORKSPACE, pending));
    assertHidden(cancelling(Scenario.WORKSPACE, pending));
    assertStillPending(pending);
  }

  private static AssistancePermission permission(String code) {
    return AssistancePermission.of(code)
        .orElseGet(() -> fail("falta a permissão " + code));
  }

  private void actAsBruno(AssistancePermission... permissions) {
    scenario.grants.allow(Scenario.WORKSPACE, permissions)
        .actAs(FakeGrants.BRUNO);
  }

  private Uni<Suggestion> reading(WorkspaceId workspace,
      Suggestion suggestion) {
    return read.execute(
        new ReadSuggestion.Command(workspace, suggestion.id()));
  }

  private Uni<CancellationReport> cancelling(WorkspaceId workspace,
      Suggestion suggestion) {
    return cancel.execute(
        new CancelSuggestion.Command(workspace, suggestion.id()));
  }

  private void assertStillPending(Suggestion suggestion) {
    assertTrue(scenario.store.stored(Scenario.WORKSPACE, suggestion.id())
        .isPending());
  }

  private static void assertHidden(Uni<?> refused) {
    AssistanceError error = assertThrows(AssistanceError.class,
        () -> awaitResult(refused));
    assertEquals(AssistanceError.Code.NOT_FOUND, error.code());
  }
}
