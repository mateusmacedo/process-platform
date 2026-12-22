package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Versions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.SubprocessCalls;
import dev.processplatform.process.graph.domain.model.VersionRef;
import io.smallrye.mutiny.Uni;

/**
 * Lê as versões que os subprocessos do desenho chamam, para a validação
 * ficar pura (ADR 0039). A validação e a publicação conferem só as chamadas
 * do próprio desenho; a simulação lê também as que as versões chamadas
 * fazem, como o workflow da execução.
 */
final class CalledVersions {

  /**
   * WHY: cada versão chamada custa uma leitura; o teto, o mesmo das leituras
   * em paralelo do board, do access e do UsedConnections, evita que um
   * processo com muitos subprocessos dispare todas as leituras de uma vez.
   */
  static final int CONCURRENCY = 4;

  private CalledVersions() {
  }

  static Uni<PublishedGraphs> of(Versions versions, WorkspaceId workspace,
      Graph graph) {
    List<VersionRef> calls = SubprocessCalls.calledIn(graph);
    if (calls.isEmpty()) {
      return Uni.createFrom().item(PublishedGraphs.none());
    }
    List<Uni<Optional<StoredVersion>>> reads = calls.stream()
        .map(call -> read(versions, workspace, call)).toList();
    return Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY).andFailFast()
        .map(found -> published(calls, found));
  }

  /**
   * As versões chamadas em qualquer nível, como o workflow as carrega: as do
   * desenho e, de cada versão lida, as que ela chama, nível a nível até
   * {@link SubprocessCalls#MAX_DEPTH}, sem ler a mesma versão duas vezes.
   */
  static Uni<PublishedGraphs> ofAllLevels(Versions versions,
      WorkspaceId workspace, Graph graph) {
    return deeper(versions, workspace, List.of(graph), 0, Map.of())
        .map(CalledVersions::found);
  }

  private static Uni<Map<VersionRef, Optional<Graph>>> deeper(
      Versions versions, WorkspaceId workspace, List<Graph> level, int depth,
      Map<VersionRef, Optional<Graph>> read) {
    List<VersionRef> calls = unread(level, read);
    if (depth >= SubprocessCalls.MAX_DEPTH || calls.isEmpty()) {
      return Uni.createFrom().item(read);
    }
    List<Uni<Optional<StoredVersion>>> reads = calls.stream()
        .map(call -> read(versions, workspace, call)).toList();
    return Uni.join().all(reads).usingConcurrencyOf(CONCURRENCY).andFailFast()
        .flatMap(found -> {
          Map<VersionRef, Optional<Graph>> next = new HashMap<>(read);
          List<Graph> nextLevel = new ArrayList<>();
          for (int index = 0; index < calls.size(); index++) {
            Optional<Graph> called = found.get(index)
                .map(stored -> stored.version().graph());
            next.put(calls.get(index), called);
            called.ifPresent(nextLevel::add);
          }
          return deeper(versions, workspace, nextLevel, depth + 1, next);
        });
  }

  private static List<VersionRef> unread(List<Graph> level,
      Map<VersionRef, Optional<Graph>> read) {
    Set<VersionRef> calls = new LinkedHashSet<>();
    for (Graph graph : level) {
      calls.addAll(SubprocessCalls.calledIn(graph));
    }
    calls.removeAll(read.keySet());
    return new ArrayList<>(calls);
  }

  private static PublishedGraphs found(Map<VersionRef, Optional<Graph>> read) {
    Map<VersionRef, Graph> graphs = new HashMap<>();
    read.forEach((call, graph) -> graph
        .ifPresent(version -> graphs.put(call, version)));
    return PublishedGraphs.of(graphs);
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
