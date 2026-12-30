package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.CLOCK;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.TOKEN_1;
import static dev.processplatform.run.core.RunSamples.TOKEN_2;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static dev.processplatform.run.core.RunSamples.context;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.WorkspaceClosure;
import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.ChildStart;
import dev.processplatform.run.core.domain.model.ParentRun;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;

/**
 * A gravação da execução filha pelo worker e a lista das filhas pela API
 * (ADR 0043).
 */
class RunChildrenTest {

  private static final ProcessRef CALLED = new ProcessRef("p-pay", 3);

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryProcessVersions versions = new InMemoryProcessVersions();
  private final InMemoryWorkspaceClosures closures = new InMemoryWorkspaceClosures();
  private final StubWorkspaceStatus status = new StubWorkspaceStatus();
  private final RecordChildRun recordChildRun = new RecordChildRun(runs,
      versions, CLOCK, new DeletedWorkspaces(closures, status));
  private final ListChildRuns listChildRuns = new ListChildRuns(grants, runs);

  private static ChildStart startOf(ActivationId activation) {
    return new ChildStart(WORKSPACE, RunId.childOf(RUN, activation),
        new ParentRun(RUN, activation), CALLED);
  }

  private ProcessRun recordChild(ActivationId activation) {
    return await(recordChildRun.execute(new RecordChildRun.Command(
        startOf(activation),
        context(Actor.system(), RUN.value() + "." + activation.value()
            + "/recorded"))));
  }

  @Test
  void recordsTheChildWithTheNameOfTheCalledProcessOnce() {
    runs.put(WORKSPACE, activeRun());
    versions.publish(WORKSPACE, new PublishedVersion(CALLED, "Pagamento",
        true));

    ProcessRun child = recordChild(TOKEN_1);
    ProcessRun again = recordChild(TOKEN_1);

    assertEquals(new RunId("r-1.token-1"), child.id());
    assertEquals(Optional.of("Pagamento"), child.processName());
    assertEquals(child.id(), again.id());
    assertEquals(1, runs.writes());
  }

  @Test
  void aChildOfACalledVersionThatIsGoneIsRecordedWithoutTheName() {
    runs.put(WORKSPACE, activeRun());

    assertEquals(Optional.empty(), recordChild(TOKEN_1).processName());
  }

  @Test
  void aChildThatLosesTheRaceReadsTheOneRecorded() {
    runs.put(WORKSPACE, activeRun());
    runs.interfere(() -> {
      if (runs.get(WORKSPACE, RunId.childOf(RUN, TOKEN_1)) == null) {
        runs.put(WORKSPACE, ProcessRun.startChild(startOf(TOKEN_1),
            activeRun(), Optional.of("Antes"), bySystem("k-before"))
            .state());
      }
    });

    assertEquals(Optional.of("Antes"), recordChild(TOKEN_1).processName());
  }

  @Test
  void aChildWithoutTheMotherIsNotRecorded() {
    assertFails(Code.NOT_FOUND, recordChildRun.execute(
        new RecordChildRun.Command(startOf(TOKEN_1),
            context(Actor.system(), "k"))));
  }

  @Test
  void listsTheChildrenOfARunFromTheOldestInPages() {
    runs.put(WORKSPACE, activeRun());
    recordChild(TOKEN_2);
    recordChild(TOKEN_1);
    grants.allow(WORKSPACE, RunPermission.READ);

    ListRuns.Page page = await(listChildRuns.execute(
        new ListChildRuns.Command(new RunTarget(WORKSPACE, RUN), null)));

    assertEquals(List.of("r-1.token-1", "r-1.token-2"),
        page.runs().stream().map(run -> run.id().value()).toList());
    assertNull(page.nextCursor());
  }

  @Test
  void theChildrenOfARunThatDoesNotExistAreNotFound() {
    grants.allow(WORKSPACE, RunPermission.READ);

    assertFails(Code.NOT_FOUND, listChildRuns.execute(
        new ListChildRuns.Command(new RunTarget(WORKSPACE, RUN), null)));
  }

  @Test
  void theChildrenNeedTheReadPermission() {
    runs.put(WORKSPACE, activeRun());
    grants.allow(WORKSPACE, RunPermission.MANAGE);

    assertFails(Code.FORBIDDEN, listChildRuns.execute(
        new ListChildRuns.Command(new RunTarget(WORKSPACE, RUN), null)));
  }

  private void deleteWorkspace() {
    closures.markClosed(new WorkspaceClosure(WORKSPACE, new PersonId("p-9"),
        "evt-9", CLOCK.instant())).await().indefinitely();
  }

  private void assertChildRefused() {
    runs.put(WORKSPACE, activeRun());

    assertFails(Code.WORKSPACE_DELETED, recordChildRun.execute(
        new RecordChildRun.Command(startOf(TOKEN_1),
            context(Actor.system(), "k"))));

    assertNull(runs.get(WORKSPACE, RunId.childOf(RUN, TOKEN_1)));
  }

  @Test
  void recordsNoChildInAMarkedWorkspace() {
    deleteWorkspace();

    assertChildRefused();
  }

  @Test
  void recordsNoChildInAWorkspaceTheAccessSaysIsDeleted() {
    status.deleted();

    assertChildRefused();
  }
}
