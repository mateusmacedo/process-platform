package dev.playground.run.core.application.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import dev.playground.run.core.domain.model.MigrationAnalysis;
import dev.playground.run.core.domain.model.MigrationAnalysisId;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.MigrationAnalyses;
import io.smallrye.mutiny.Uni;

public class InMemoryMigrationAnalyses implements MigrationAnalyses {

  private final Map<MigrationAnalysisId, MigrationAnalysis> analyses = new ConcurrentHashMap<>();

  @Override
  public Uni<Optional<MigrationAnalysis>> find(WorkspaceId workspace,
      MigrationAnalysisId id) {
    return Uni.createFrom().item(Optional.ofNullable(analyses.get(id)));
  }

  @Override
  public Uni<MigrationAnalysis> save(WorkspaceId workspace,
      MigrationAnalysis analysis) {
    analyses.put(analysis.id(), analysis);
    return Uni.createFrom().item(analysis);
  }

  public void clear() {
    analyses.clear();
  }
}
