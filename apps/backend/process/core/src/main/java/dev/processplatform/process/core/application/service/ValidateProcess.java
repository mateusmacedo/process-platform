package dev.processplatform.process.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.CollaborationReferences;
import dev.processplatform.process.core.domain.model.ProcessDocument;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ValidationIssue;
import dev.processplatform.process.core.domain.model.VersionConnections;
import dev.processplatform.process.core.domain.model.WorkspaceConnections;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Definitions;
import dev.processplatform.process.core.domain.port.out.Grants;
import dev.processplatform.process.core.domain.port.out.Versions;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import io.smallrye.mutiny.Uni;

/**
 * Valida o grafo em edição: os problemas do nível raiz e, por subprocesso,
 * os do canvas de dentro, para o editor mostrá-los sem outro pedido.
 *
 * <p>
 * NOTE: as conexões que os blocos usam ({@link GraphCheck}) são lidas do
 * workspace como na publicação, para o editor ver antes de publicar a
 * conexão que sumiu ou que é de outro tipo (ADR 0044); e também os parceiros
 * e as versões que a colaboração cita (ADR 0059).
 */
public final class ValidateProcess {

  public record Command(WorkspaceId workspace, ProcessId process,
      ProcessDocument document) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(process, "process");
      Objects.requireNonNull(document, "document");
    }
  }

  /** Os problemas do canvas de um subprocesso, pelo caminho de ids de nó. */
  public record Level(List<String> path, List<ValidationIssue> issues) {

    public Level {
      path = List.copyOf(path);
      issues = List.copyOf(issues);
    }
  }

  public record Result(List<ValidationIssue> issues, List<Level> levels) {

    public Result {
      issues = List.copyOf(issues);
      levels = List.copyOf(levels);
    }
  }

  private final Grants grants;
  private final Definitions definitions;
  private final Versions versions;
  private final GraphCheck check;

  public ValidateProcess(Grants grants, Definitions definitions,
      Versions versions, GraphCheck check) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.versions = Objects.requireNonNull(versions, "versions");
    this.check = Objects.requireNonNull(check, "check");
  }

  /**
   * O que a validação lê antes: as versões chamadas, as conexões e o que a
   * colaboração cita.
   */
  private record Reads(PublishedGraphs published,
      WorkspaceConnections connections, CollaborationReferences references) {
  }

  public Uni<Result> execute(Command command) {
    Graph graph = command.document().graph();
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(found -> Uni.combine().all()
            .unis(CalledVersions.of(versions, command.workspace(), graph),
                UsedConnections.of(check.connections(), command.workspace(),
                    VersionConnections.withEndPoints(graph,
                        check.connectionsOf().apply(graph))),
                CollaborationReads.of(check.partners(), versions,
                    command.workspace(), graph))
            .asTuple())
        .map(loaded -> validate(graph, new Reads(loaded.getItem1(),
            loaded.getItem2(), loaded.getItem3())));
  }

  private Result validate(Graph graph, Reads reads) {
    List<Level> levels = new ArrayList<>();
    collectLevels(graph, List.of(), reads, levels);
    return new Result(check.validator().validate(graph, reads.published(),
        reads.connections(), reads.references()), levels);
  }

  /** O canvas interno vai com as definições do processo. */
  private void collectLevels(Graph graph, List<String> parent, Reads reads,
      List<Level> levels) {
    for (Node node : graph.nodes()) {
      Graph drawn = node.data().process();
      if (drawn == null) {
        continue;
      }
      Graph inner = drawn.withDeclarations(graph.declarations());
      List<String> path = new ArrayList<>(parent);
      path.add(node.id());
      levels.add(new Level(path, check.validator().validateLevel(inner,
          node, reads.published(), reads.connections())));
      collectLevels(inner, path, reads, levels);
    }
  }
}
