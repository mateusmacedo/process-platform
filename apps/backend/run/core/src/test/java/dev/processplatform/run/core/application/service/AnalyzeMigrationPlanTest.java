package dev.processplatform.run.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.run.core.RunSamples;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CommandRequest;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationPlanId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.RunMigrationVerdict;
import dev.processplatform.run.core.domain.model.RunPermission;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationReanalysis;
import io.smallrye.mutiny.Uni;

class AnalyzeMigrationPlanTest {

  private static final WorkspaceId WORKSPACE = RunSamples.WORKSPACE;
  private static final MigrationPlanId PLAN = new MigrationPlanId("plan-1");
  private static final ProcessRef OTHER = new ProcessRef("p-other", 1);
  private static final CommandRequest COMMAND = new CommandRequest(
      new IdempotencyKey("k-analysis"), "hash-1", "corr-1");

  private InMemoryRuns runs;
  private InMemoryMigrationPlans plans;
  private InMemoryMigrationAnalyses analyses;
  private InMemoryMigrationRequests requests;
  private Clock clock;
  private FakeGrants grants;
  private int reanalysed;
  private final List<String> operations = new ArrayList<>();
  private MigrationReanalysis reanalysis;
  private MigrationAnalysisId analysisId;

  @BeforeEach
  void setUp() {
    clock = Clock.fixed(RunSamples.NOW, ZoneOffset.UTC);
    grants = new FakeGrants().allow(WORKSPACE, RunPermission.MIGRATE);
    runs = new InMemoryRuns();
    plans = new InMemoryMigrationPlans();
    analyses = new InMemoryMigrationAnalyses();
    requests = new InMemoryMigrationRequests(analyses,
        new InMemoryMigrationBatches(), new InMemoryMigrationRecords());
    reanalysis = (workspace, plan, run, phase, correlation) -> {
      reanalysed++;
      operations.add(correlation);
      return Uni.createFrom().item(migratable());
    };
    plans.save(WORKSPACE, new MigrationPlan(PLAN, WORKSPACE, RunSamples.PROCESS,
        new ProcessRef("p-buy", 3), Map.of(), Revision.unsaved(),
        Actor.system(), RunSamples.NOW)).await().indefinitely();
    analysisId = new RequestMigrationAnalysis(grants, plans, analyses, requests,
        clock).execute(WORKSPACE, PLAN, COMMAND).await().indefinitely().id();
  }

  @Test
  void theDoneAnalysisHasOneEntryPerOpenRunOfTheSourceProcess() {
    runs.put(WORKSPACE, runOf(new RunId("r-1"), RunSamples.PROCESS));
    runs.put(WORKSPACE, runOf(new RunId("r-2"), RunSamples.PROCESS));
    runs.put(WORKSPACE, runOf(new RunId("r-3"), OTHER));

    MigrationAnalysis done = analyse();

    assertEquals(MigrationAnalysis.Status.DONE, done.status());
    assertEquals(List.of(new RunId("r-1"), new RunId("r-2")),
        done.entries().stream().map(MigrationAnalysis.Entry::run).toList());
    assertEquals(Optional.empty(), done.note());
    assertEquals(Optional.of(RunSamples.CARD), done.entries().get(0).card());
    assertEquals(List.of("corr-1", "corr-1"), operations);
  }

  @Test
  void aBrokenReadEndsTheAnalysisAsFailedWithAFixedNote() {
    runs.put(WORKSPACE, runOf(new RunId("r-1"), RunSamples.PROCESS));
    reanalysis = (workspace, plan, run, phase, correlation) -> Uni.createFrom()
        .failure(new IllegalStateException("detalhe interno"));

    MigrationAnalysis failed = analyse();

    assertEquals(MigrationAnalysis.Status.FAILED, failed.status());
    assertEquals(Optional.of(AnalyzeMigrationPlan.FAILED_NOTE),
        failed.note());
    assertTrue(failed.entries().isEmpty());
  }

  @Test
  void theCapCutsTheScanAndSaysSo() {
    for (int index = 1; index <= AnalyzeMigrationPlan.MAX_RUNS + 1; index++) {
      runs.put(WORKSPACE, runOf(new RunId("r-" + index), RunSamples.PROCESS));
    }

    MigrationAnalysis done = analyse();

    assertEquals(AnalyzeMigrationPlan.MAX_RUNS, done.entries().size());
    assertEquals(Optional.of(AnalyzeMigrationPlan.TRUNCATED_NOTE), done.note());
  }

  @Test
  void aFinishedAnalysisIsReturnedAsItIsWithoutReanalysing() {
    runs.put(WORKSPACE, runOf(new RunId("r-1"), RunSamples.PROCESS));
    analyse();
    int before = reanalysed;

    MigrationAnalysis again = analyse();

    assertEquals(MigrationAnalysis.Status.DONE, again.status());
    assertEquals(before, reanalysed);
    assertFalse(again.entries().isEmpty());
  }

  private MigrationAnalysis analyse() {
    return new AnalyzeMigrationPlan(analyses, plans, runs, reanalysis, clock)
        .execute(WORKSPACE, analysisId, "corr-1").await().indefinitely();
  }

  private static RunMigrationVerdict migratable() {
    return new RunMigrationVerdict.Migratable(new ResumeEntry("step-in",
        "act-1", 1, List.of(), Map.of(), Map.of(), null, null, null),
        List.of(), List.of());
  }

  private static ProcessRun runOf(RunId run, ProcessRef process) {
    StartRequest base = RunSamples.startRequest();
    StartRequest request = new StartRequest(base.workspace(), run, base.card(),
        base.board(), base.binding(), process, base.milestones(),
        base.trigger(), base.cardAssignee(), base.chain());
    return ProcessRun.start(request, Optional.of(new PublishedVersion(process,
        "Compra", true)), new Authorship(WORKSPACE, Actor.system(),
            new IdempotencyKey("start-" + run.value()), RunSamples.NOW))
        .state();
  }
}
