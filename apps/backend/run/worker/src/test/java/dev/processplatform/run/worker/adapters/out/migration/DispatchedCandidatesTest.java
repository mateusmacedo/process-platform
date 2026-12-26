package dev.processplatform.run.worker.adapters.out.migration;

import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidate.Kind;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.InterpreterEffect.StepOpened;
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
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.worker.adapters.in.engine.MigrationVersions;
import io.smallrye.mutiny.Uni;

/** Os candidatos da tarefa aberta, lidos do pedido de abertura dela. */
class DispatchedCandidatesTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final Instant AT = Instant.parse("2026-12-19T12:00:00Z");
  private static final ProcessRef FROM = new ProcessRef("p-buy", 2);
  private static final ProcessRef TO = new ProcessRef("p-buy", 3);

  @Test
  void readsTheCandidatesOfTheDispatchedTask() {
    assertEquals(
        Optional.of(new StepCandidates(
            List.of(new StepCandidate(Kind.PERSON, "p-1"),
                new StepCandidate(Kind.UNIT, "u-1")))),
        DispatchedCandidates.in("""
            {"candidates":[{"kind":"person","id":"p-1"},
            {"kind":"unit","id":"u-1"}]}"""));
  }

  @Test
  void theEmptyListIsOfNobodyAndNotAnAbsence() {
    assertEquals(Optional.of(new StepCandidates(List.of())),
        DispatchedCandidates.in("{\"candidates\":[]}"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"candidates\":null}", "não é json"})
  void aBodyWithoutTheListHasNoCandidates(String body) {
    assertEquals(Optional.empty(), DispatchedCandidates.in(body));
  }

  @Test
  void leavesOutTheCandidateItDoesNotKnow() {
    assertEquals(Optional.of(new StepCandidates(List.of())),
        DispatchedCandidates
            .in("{\"candidates\":[{\"kind\":\"team\",\"id\":\"t-1\"},"
                + "{\"kind\":\"group\"}]}"));
  }

  @Test
  void theReanalysisTakesTheCandidatesOfTheOpenTaskToTheNewRun() {
    RunMigrationVerdict verdict = verdictFor("{\"candidates\":[]}");

    assertEquals(new StepCandidates(List.of()),
        assertInstanceOf(RunMigrationVerdict.Migratable.class, verdict)
            .entry().candidates());
  }

  private static RunMigrationVerdict verdictFor(String dispatch) {
    ProcessVersions versions = mock(ProcessVersions.class);
    MigrationVersions levels = mock(MigrationVersions.class);
    RunTimeline timeline = mock(RunTimeline.class);
    when(levels.levelOf(any(), any(), any())).thenReturn(Uni.createFrom()
        .item(RunLevel.of(around(node("h", NodeKind.HUMAN_TASK)),
            PublishedGraphs.none(), Semantics.CURRENT)));
    when(versions.find(any(), any(), any())).thenReturn(Uni.createFrom()
        .item(new PublishedVersion(TO, "Compra", true)));
    when(timeline.list(any(), any())).thenReturn(Uni.createFrom()
        .item(new RunTimeline.Results(List.of(new TimelineEntry("evt-1",
            "task.dispatched.v1", "system", AT, "corr-1", "evt-cause",
            dispatch)), null)));
    return new ProcessMigrationReanalysis(versions, levels, timeline)
        .reanalyze(WORKSPACE, plan(), waitingRun(),
            RunMigrationAnalyzer.Phase.PREVIEW, "corr-1")
        .await().indefinitely();
  }

  private static MigrationPlan plan() {
    return new MigrationPlan(new MigrationPlanId("plan-1"), WORKSPACE, FROM,
        TO, Map.of("h", "h"), Revision.unsaved(), Actor.system(), AT);
  }

  /** A execução ativa, com a tarefa "h" à espera de uma pessoa. */
  private static ProcessRun waitingRun() {
    StartRequest request = new StartRequest(WORKSPACE, new RunId("r-1"),
        new CardId("c-1"), new BoardId("b-1"), new BindingRef("k-buy", 1),
        FROM, List.of(), Trigger.COLUMN, Optional.empty());
    TaskForm form = new TaskForm(TaskForm.StepKind.HUMAN_TASK,
        TaskForm.Resolution.COMPLETE, List.of(), List.of(), List.of(),
        Map.of(), Optional.empty());
    return ProcessRun
        .start(request,
            Optional.of(new PublishedVersion(FROM, "Compra", true)),
            by("evt-start"))
        .state()
        .project(new StepOpened(new ActivationId("token-1"), "h", "Conferir",
            form, Optional.empty(), Optional.empty()), by("evt-opened"))
        .state();
  }

  private static Authorship by(String cause) {
    return new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey(cause), AT);
  }
}
