package dev.playground.process.core.application.service;

import dev.playground.process.core.domain.model.Graph;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.PublishedGraphs;
import dev.playground.process.core.domain.model.StoredVersion;
import dev.playground.process.core.domain.model.SubprocessCall;
import dev.playground.process.core.domain.model.VersionRef;
import dev.playground.process.core.domain.model.WorkspaceId;
import dev.playground.process.core.domain.port.out.Versions;
import io.smallrye.mutiny.Uni;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lê as versões que os subprocessos do desenho chamam, para a validação
 * ficar pura (ADR 0039).
 */
final class CalledVersions {

  private CalledVersions() {
  }

  static Uni<PublishedGraphs> of(Versions versions, WorkspaceId workspace,
      Graph graph) {
    List<VersionRef> calls = SubprocessCall.calledIn(graph);
    if (calls.isEmpty()) {
      return Uni.createFrom().item(PublishedGraphs.none());
    }
    List<Uni<Optional<StoredVersion>>> reads = calls.stream()
        .map(call -> read(versions, workspace, call)).toList();
    return Uni.join().all(reads).andFailFast()
        .map(found -> published(calls, found));
  }

  private static Uni<Optional<StoredVersion>> read(Versions versions,
      WorkspaceId workspace, VersionRef call) {
    return versions
        .find(workspace, new ProcessId(call.definitionId()), call.version())
        .map(Optional::ofNullable);
  }

  private static PublishedGraphs published(List<VersionRef> calls,
      List<Optional<StoredVersion>> found) {
    Map<VersionRef, Graph> graphs = new HashMap<>();
    for (int index = 0; index < calls.size(); index++) {
      VersionRef call = calls.get(index);
      found.get(index)
          .ifPresent(stored -> graphs.put(call, stored.version().graph()));
    }
    return PublishedGraphs.of(graphs);
  }
}
