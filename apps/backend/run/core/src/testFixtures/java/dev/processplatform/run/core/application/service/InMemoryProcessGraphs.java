package dev.processplatform.run.core.application.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.ProcessGraphs;
import io.smallrye.mutiny.Uni;

public class InMemoryProcessGraphs implements ProcessGraphs {

  private final Map<ProcessRef, Graph> graphs = new ConcurrentHashMap<>();

  public void put(ProcessRef version, Graph graph) {
    graphs.put(version, graph);
  }

  @Override
  public Uni<Optional<Graph>> find(WorkspaceId workspace, ProcessRef version) {
    return Uni.createFrom().item(Optional.ofNullable(graphs.get(version)));
  }

  public void clear() {
    graphs.clear();
  }
}
