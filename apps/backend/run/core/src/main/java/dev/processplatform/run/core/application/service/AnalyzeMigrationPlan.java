package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunMigrationAnalyzer;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationAnalyses;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import dev.processplatform.run.core.domain.port.out.MigrationReanalysis;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * O consumidor de {@code run.analysis-requested.v1}: analisa, em fase prévia,
 * as execuções abertas do processo de origem do plano e grava o relatório.
 *
 * <p>
 * NOTE: o teto de {@link #MAX_RUNS} execuções por análise corta a varredura e
 * registra um aviso na nota; a análise continua {@code DONE} com as que
 * couberam. Quem quiser as demais roda outra análise depois de migrar estas.
 *
 * <p>
 * WHY: a mensagem repetida recalcula os mesmos vereditos e grava as mesmas
 * entradas, porque a chave de cada entrada é a execução; uma análise já
 * concluída ou falha é devolvida como está, sem refazer nada.
 */
public final class AnalyzeMigrationPlan {

  public static final int MAX_RUNS = 500;
  static final int PAGE = 100;
  static final String TRUNCATED_NOTE = "A análise parou em " + MAX_RUNS
      + " execuções; as demais não foram avaliadas.";
  static final String FAILED_NOTE = "A análise falhou ao ler as execuções. Tente de novo.";
  static final String PLAN_MISSING_NOTE = "O plano de migração não foi encontrado.";

  private final MigrationAnalyses analyses;
  private final MigrationPlans plans;
  private final Runs runs;
  private final MigrationReanalysis reanalysis;
  private final Clock clock;

  public AnalyzeMigrationPlan(MigrationAnalyses analyses, MigrationPlans plans,
      Runs runs, MigrationReanalysis reanalysis, Clock clock) {
    this.analyses = Objects.requireNonNull(analyses, "analyses");
    this.plans = Objects.requireNonNull(plans, "plans");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.reanalysis = Objects.requireNonNull(reanalysis, "reanalysis");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<MigrationAnalysis> execute(WorkspaceId workspace,
      MigrationAnalysisId id, String correlationId) {
    return analyses.find(workspace, id).flatMap(found -> {
      if (found.isEmpty()) {
        return Uni.createFrom().failure(RunError.notFound(
            "A análise de migração não foi encontrada."));
      }
      MigrationAnalysis analysis = found.get();
      if (analysis.status() != MigrationAnalysis.Status.RUNNING) {
        return Uni.createFrom().item(analysis);
      }
      return plans.find(workspace, analysis.plan()).flatMap(plan -> plan
          .map(current -> analyse(workspace, analysis, current, correlationId))
          .orElseGet(() -> save(workspace,
              analysis.fail(PLAN_MISSING_NOTE, clock.instant()))));
    });
  }

  private Uni<MigrationAnalysis> analyse(WorkspaceId workspace,
      MigrationAnalysis analysis, MigrationPlan plan, String correlationId) {
    return candidates(workspace, plan, Lifecycle.ACTIVE, null,
        new ArrayList<>())
        .flatMap(found -> candidates(workspace, plan, Lifecycle.PAUSED, null,
            found))
        .flatMap(found -> verdicts(workspace, plan, found, 0,
            new ArrayList<>(), correlationId)
            .map(entries -> {
              boolean truncated = found.size() > MAX_RUNS;
              return new Outcome(entries, truncated);
            }))
        .flatMap(outcome -> save(workspace, analysis.finish(outcome.entries(),
            outcome.truncated()
                ? Optional.of(TRUNCATED_NOTE)
                : Optional.empty(),
            clock.instant())))
        .onFailure().recoverWithUni(failure -> save(workspace,
            analysis.fail(FAILED_NOTE, clock.instant())));
  }

  private Uni<List<ProcessRun>> candidates(WorkspaceId workspace,
      MigrationPlan plan, Lifecycle state, String cursor,
      List<ProcessRun> found) {
    if (found.size() > MAX_RUNS) {
      return Uni.createFrom().item(found);
    }
    return runs.list(workspace, new Runs.Listing(Optional.of(state),
        Optional.empty(), cursor, PAGE)).flatMap(results -> {
          for (ProcessRun run : results.runs()) {
            if (run.process().equals(plan.from())) {
              found.add(run);
            }
          }
          if (results.nextCursor() == null) {
            return Uni.createFrom().item(found);
          }
          return candidates(workspace, plan, state, results.nextCursor(),
              found);
        });
  }

  private Uni<List<MigrationAnalysis.Entry>> verdicts(WorkspaceId workspace,
      MigrationPlan plan, List<ProcessRun> found, int index,
      List<MigrationAnalysis.Entry> done, String correlationId) {
    int limit = Math.min(found.size(), MAX_RUNS);
    if (index == limit) {
      return Uni.createFrom().item(done);
    }
    ProcessRun run = found.get(index);
    return reanalysis.reanalyze(workspace, plan, run,
        RunMigrationAnalyzer.Phase.PREVIEW, correlationId)
        .flatMap(verdict -> {
          done.add(new MigrationAnalysis.Entry(run.id(), run.revision(),
              verdict, Optional.ofNullable(run.card()), stepOf(run)));
          return verdicts(workspace, plan, found, index + 1, done,
              correlationId);
        });
  }

  /** O passo em que a execução espera, quando ela tem uma só ficha aberta. */
  private static Optional<String> stepOf(ProcessRun run) {
    if (run.activations().size() != 1) {
      return Optional.empty();
    }
    return Optional.of(run.activations().get(0).step());
  }

  private Uni<MigrationAnalysis> save(WorkspaceId workspace,
      MigrationAnalysis analysis) {
    return analyses.save(workspace, analysis);
  }

  private record Outcome(List<MigrationAnalysis.Entry> entries,
      boolean truncated) {
  }
}
