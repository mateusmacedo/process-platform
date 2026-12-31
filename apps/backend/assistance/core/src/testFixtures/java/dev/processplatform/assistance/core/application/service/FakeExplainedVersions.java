package dev.processplatform.assistance.core.application.service;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ExplainedVersions;
import dev.processplatform.process.graph.domain.model.Graph;
import io.smallrye.mutiny.Uni;

/** A versão publicada no {@code process}. */
public final class FakeExplainedVersions implements ExplainedVersions {

  private final List<String> calls = new ArrayList<>();
  private RuntimeException failure;
  private boolean silent;

  public List<String> calls() {
    return List.copyOf(calls);
  }

  public void failWith(RuntimeException error) {
    failure = error;
  }

  public void neverAnswer() {
    silent = true;
  }

  @Override
  public Uni<Graph> read(WorkspaceId workspace, String processId,
      int version) {
    calls.add("read " + processId + " " + version);
    if (silent) {
      return Uni.createFrom().nothing();
    }
    return failure == null
        ? Uni.createFrom().item(PathSamples.graph())
        : Uni.createFrom().failure(failure);
  }
}
