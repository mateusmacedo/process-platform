package dev.processplatform.run.worker.adapters.out.migration;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.run.core.domain.model.MigrationPlan;
import dev.processplatform.run.core.domain.model.MigrationTarget;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationTargets;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import dev.processplatform.run.worker.adapters.in.engine.MigrationVersions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * O destino de um plano: a versão publicada de destino e as chaves dos marcos
 * que os nós dela pedem, na ordem do desenho.
 */
@ApplicationScoped
public class ProcessMigrationTargets implements MigrationTargets {

  private final ProcessVersions versions;
  private final MigrationVersions levels;

  public ProcessMigrationTargets(ProcessVersions versions,
      MigrationVersions levels) {
    this.versions = versions;
    this.levels = levels;
  }

  @Override
  public Uni<MigrationTarget> resolve(WorkspaceId workspace,
      MigrationPlan plan, String correlationId) {
    return versions.find(workspace, plan.to(), correlationId)
        .flatMap(published -> levels
            .levelOf(workspace, plan.to(), correlationId)
            .map(level -> new MigrationTarget(plan.to(),
                Optional.ofNullable(published), milestonesOf(level))));
  }

  public static List<String> milestonesOf(RunLevel level) {
    Set<String> milestones = new LinkedHashSet<>();
    collect(level, milestones);
    return List.copyOf(milestones);
  }

  /**
   * Os marcos do nível e dos subprocessos embutidos, em qualquer profundidade.
   */
  private static void collect(RunLevel level, Set<String> milestones) {
    for (RunStep step : level.steps()) {
      String milestone = step.milestone();
      if (milestone != null && !milestone.isBlank()) {
        milestones.add(milestone);
      }
      if (step.inner() != null) {
        collect(step.inner(), milestones);
      }
    }
  }
}
