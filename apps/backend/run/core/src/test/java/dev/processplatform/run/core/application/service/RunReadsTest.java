package dev.processplatform.run.core.application.service;

import static dev.processplatform.run.core.RunSamples.BINDING;
import static dev.processplatform.run.core.RunSamples.BOARD;
import static dev.processplatform.run.core.RunSamples.BRUNO;
import static dev.processplatform.run.core.RunSamples.CARD;
import static dev.processplatform.run.core.RunSamples.NOW;
import static dev.processplatform.run.core.RunSamples.PROCESS;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.VERSION;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.activeRun;
import static dev.processplatform.run.core.RunSamples.assertFails;
import static dev.processplatform.run.core.RunSamples.await;
import static dev.processplatform.run.core.RunSamples.bySystem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.RunError.Code;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;

/**
 * As leituras da API: a execução, as listas do workspace e do cartão e a
 * linha do tempo, todas com {@code executions:read}.
 */
class RunReadsTest {

  private static final WorkspaceId OTHER = new WorkspaceId("w-2");

  private final FakeGrants grants = new FakeGrants();
  private final InMemoryRuns runs = new InMemoryRuns();
  private final InMemoryRunTimeline timeline = new InMemoryRunTimeline();
  private final ViewRun viewRun = new ViewRun(grants, runs);
  private final ListRuns listRuns = new ListRuns(grants, runs);
  private final ListRunTimeline listRunTimeline = new ListRunTimeline(grants,
      runs, timeline);

  private static ProcessRun runOf(String id, String card, int minutes) {
    return ProcessRun.start(
        new StartRequest(WORKSPACE, new RunId(id), new CardId(card), BOARD,
            BINDING, PROCESS, List.of(), Trigger.MANUAL, Optional.empty()),
        Optional.of(VERSION),
        new Authorship(WORKSPACE, Actor.of(BRUNO),
            new IdempotencyKey("evt-" + id),
            NOW.plus(Duration.ofMinutes(minutes))))
        .state();
  }

  private static ProcessRun paused(ProcessRun run) {
    return run.reconcile(new EngineState.Paused(), bySystem("evt-paused"))
        .state();
  }

  private static TimelineEntry entry(String eventId) {
    return new TimelineEntry(eventId, "run.started.v1", "p-bruno", NOW,
        "corr-1", "evt-start", "{}");
  }

  private List<String> ids(ListRuns.Page page) {
    return page.runs().stream().map(run -> run.id().value()).toList();
  }

  @Test
  void readsTheRunOfTheWorkspace() {
    runs.put(WORKSPACE, activeRun());
    grants.allow(WORKSPACE, RunPermission.READ);

    assertEquals(RUN,
        await(viewRun.execute(new RunTarget(WORKSPACE, RUN))).id());
  }

  @Test
  void aRunOfAnotherWorkspaceOrStillStartingIsNotFound() {
    runs.put(OTHER, activeRun());
    grants.allow(WORKSPACE, RunPermission.READ);

    assertFails(Code.NOT_FOUND,
        viewRun.execute(new RunTarget(WORKSPACE, RUN)));
  }

  @Test
  void readingNeedsTheReadPermission() {
    runs.put(WORKSPACE, activeRun());
    grants.allow(WORKSPACE, RunPermission.MANAGE);

    assertFails(Code.FORBIDDEN,
        viewRun.execute(new RunTarget(WORKSPACE, RUN)));
    assertFails(Code.FORBIDDEN, listRuns.execute(new ListRuns.Command(
        WORKSPACE, Optional.empty(), Optional.empty(), null)));
    assertFails(Code.FORBIDDEN, listRunTimeline.execute(
        new ListRunTimeline.Command(new RunTarget(WORKSPACE, RUN), null)));
  }

  @Test
  void listsTheRunsOfTheWorkspaceByLifecycleAndStart() {
    runs.put(WORKSPACE, runOf("r-3", "c-1", 3));
    runs.put(WORKSPACE, paused(runOf("r-1", "c-2", 1)));
    runs.put(WORKSPACE, runOf("r-2", "c-1", 2));
    grants.allow(WORKSPACE, RunPermission.READ);

    ListRuns.Page all = await(listRuns.execute(new ListRuns.Command(
        WORKSPACE, Optional.empty(), Optional.empty(), null)));
    ListRuns.Page paused = await(listRuns.execute(new ListRuns.Command(
        WORKSPACE, Optional.of(Lifecycle.PAUSED), Optional.empty(), null)));

    assertEquals(List.of("r-2", "r-3", "r-1"), ids(all));
    assertNull(all.nextCursor());
    assertEquals(List.of("r-1"), ids(paused));
  }

  @Test
  void listsTheRunsOfACardInPages() {
    for (int index = 0; index < ListRuns.PAGE_SIZE + 2; index++) {
      runs.put(WORKSPACE, runOf("r-" + (100 + index), "c-1", index));
    }
    runs.put(WORKSPACE, runOf("r-other", "c-9", 0));
    grants.allow(WORKSPACE, RunPermission.READ);

    ListRuns.Page first = await(listRuns.execute(new ListRuns.Command(
        WORKSPACE, Optional.empty(), Optional.of(CARD), null)));
    ListRuns.Page second = await(listRuns.execute(new ListRuns.Command(
        WORKSPACE, Optional.empty(), Optional.of(CARD), first.nextCursor())));

    assertEquals(ListRuns.PAGE_SIZE, first.runs().size());
    assertEquals("r-100", ids(first).get(0));
    assertEquals(List.of("r-120", "r-121"), ids(second));
    assertNull(second.nextCursor());
  }

  @Test
  void aListingOfACardDoesNotTakeTheLifecycle() {
    Optional<Lifecycle> active = Optional.of(Lifecycle.ACTIVE);
    Optional<CardId> card = Optional.of(CARD);

    assertThrows(IllegalArgumentException.class,
        () -> new Runs.Listing(active, card, null, 20));
  }

  @Test
  void listsTheTimelineOfTheRunFromTheNewest() {
    runs.put(WORKSPACE, activeRun());
    timeline.append(WORKSPACE, RUN, entry("e-1"));
    timeline.append(WORKSPACE, RUN, entry("e-2"));
    grants.allow(WORKSPACE, RunPermission.READ);

    RunTimeline.Results page = await(listRunTimeline.execute(
        new ListRunTimeline.Command(new RunTarget(WORKSPACE, RUN), null)));

    assertEquals(List.of("e-2", "e-1"),
        page.entries().stream().map(TimelineEntry::eventId).toList());
    assertNull(page.nextCursor());
  }

  @Test
  void theTimelineOfARunThatIsNotThereIsNotFound() {
    grants.allow(WORKSPACE, RunPermission.READ);

    assertFails(Code.NOT_FOUND, listRunTimeline.execute(
        new ListRunTimeline.Command(new RunTarget(WORKSPACE, RUN), null)));
  }

  @Test
  void aCursorThatTheListDidNotGiveIsInvalid() {
    runs.put(WORKSPACE, activeRun());
    grants.allow(WORKSPACE, RunPermission.READ);

    assertFails(Code.INVALID_INPUT, listRuns.execute(new ListRuns.Command(
        WORKSPACE, Optional.empty(), Optional.empty(), "x")));
    assertFails(Code.INVALID_INPUT, listRunTimeline.execute(
        new ListRunTimeline.Command(new RunTarget(WORKSPACE, RUN), "99")));
  }
}
