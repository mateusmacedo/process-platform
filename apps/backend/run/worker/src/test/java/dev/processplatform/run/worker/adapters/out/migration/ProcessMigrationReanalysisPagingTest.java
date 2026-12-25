package dev.processplatform.run.worker.adapters.out.migration;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationAnalyzer;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.RunTimeline.Results;
import dev.processplatform.run.worker.adapters.in.engine.MigrationVersions;
import io.smallrye.mutiny.Uni;

class ProcessMigrationReanalysisPagingTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Instant AT = Instant.parse("2026-12-19T12:00:00Z");
  private static final String DISPATCH = "task.dispatched.v1";
  private static final String PERSON = "{\"assignee\":{\"kind\":\"person\",\"id\":\"p-9\"}}";

  private final ProcessVersions versions = mock(ProcessVersions.class);
  private final MigrationVersions levels = mock(MigrationVersions.class);
  private final RunTimeline timeline = mock(RunTimeline.class);
  private final ProcessMigrationReanalysis reanalysis = new ProcessMigrationReanalysis(
      versions, levels, timeline);

  @Test
  void theDispatchOfTheOpenTaskIsFoundOnALaterPage() {
    when(timeline.list(any(), any())).thenReturn(
        Uni.createFrom().item(new Results(List.of(entry("x.v1", "{}")), "c1")))
        .thenReturn(
            Uni.createFrom()
                .item(new Results(List.of(entry(DISPATCH, PERSON)), null)));

    verdict(published());

    verify(timeline, times(2)).list(any(), any());
  }

  @Test
  void theTimelineEndsWhenThereIsNoCursor() {
    when(timeline.list(any(), any())).thenReturn(
        Uni.createFrom().item(new Results(List.of(entry("x.v1", "{}")), null)));

    verdict(published());

    verify(timeline, times(1)).list(any(), any());
  }

  @Test
  void theSearchStopsAtThePageLimit() {
    when(timeline.list(any(), any())).thenReturn(
        Uni.createFrom().item(new Results(List.of(), "more")));

    verdict(published());

    verify(timeline, times(20)).list(any(), any());
  }

  @Test
  void aTargetVersionThatIsNotActiveStillGivesAVerdict() {
    when(timeline.list(any(), any())).thenReturn(
        Uni.createFrom().item(new Results(List.of(), null)));

    assertNotNull(verdict(Uni.createFrom().item(new PublishedVersion(
        new ProcessRef("p-buy", 3), "Compra", false))));
  }

  @Test
  void aTargetVersionThatDoesNotExistStillGivesAVerdict() {
    when(timeline.list(any(), any())).thenReturn(
        Uni.createFrom().item(new Results(List.of(), null)));

    assertNotNull(verdict(Uni.createFrom().nullItem()));
  }

  private Uni<PublishedVersion> published() {
    return Uni.createFrom().item(
        new PublishedVersion(new ProcessRef("p-buy", 3), "Compra", true));
  }

  private RunMigrationVerdict verdict(Uni<PublishedVersion> target) {
    when(levels.levelOf(any(), any(), eq("corr-1"))).thenReturn(
        Uni.createFrom().item(RunLevel.empty(Semantics.CURRENT)));
    when(versions.find(any(), any(), eq("corr-1"))).thenReturn(target);
    return reanalysis.reanalyze(WORKSPACE, plan(), activeRun(),
        RunMigrationAnalyzer.Phase.AFTER_PAUSE, "corr-1")
        .await().indefinitely();
  }

  private static TimelineEntry entry(String type, String body) {
    return new TimelineEntry("evt-" + type, type, "system", AT, "corr-1",
        "evt-cause", body);
  }

  private static MigrationPlan plan() {
    return new MigrationPlan(new MigrationPlanId("plan-1"), WORKSPACE,
        new ProcessRef("p-buy", 2), new ProcessRef("p-buy", 3), Map.of(),
        Revision.unsaved(), Actor.system(), AT);
  }

  private static ProcessRun activeRun() {
    ProcessRef process = new ProcessRef("p-buy", 2);
    StartRequest request = new StartRequest(WORKSPACE, new RunId("r-1"),
        new CardId("c-1"), new BoardId("b-1"), new BindingRef("k-buy", 1),
        process, List.of(), Trigger.COLUMN, Optional.empty());
    return ProcessRun.start(request,
        Optional.of(new PublishedVersion(process, "Compras", true)),
        new Authorship(WORKSPACE, Actor.system(), new IdempotencyKey("evt-s"),
            AT))
        .state();
  }
}
