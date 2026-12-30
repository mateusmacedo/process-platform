package dev.processplatform.process.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.Names;

/**
 * Um conjunto de dados de exemplo da simulação, sem os valores; o autor é quem
 * fez a última gravação.
 */
public record SampleSet(SampleSetId id, WorkspaceId workspace,
    ProcessId process, String name, PersonId author, Instant updatedAt,
    long revision) {

  public static final int MAX_PER_PROCESS = 20;
  public static final Duration LIFETIME = Duration.ofDays(90);

  public SampleSet {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(process, "process");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(author, "author");
    Objects.requireNonNull(updatedAt, "updatedAt");
  }

  public String nameKey() {
    return Names.key(name);
  }

  public Instant expiresAt() {
    return updatedAt.plus(LIFETIME);
  }
}
