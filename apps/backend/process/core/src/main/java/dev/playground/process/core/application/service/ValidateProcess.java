package dev.playground.process.core.application.service;

import dev.playground.process.core.domain.model.GraphValidator;
import dev.playground.process.core.domain.model.ProcessDocument;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.ProcessPermission;
import dev.playground.process.core.domain.model.ValidationIssue;
import dev.playground.process.core.domain.model.WorkspaceId;
import dev.playground.process.core.domain.port.out.Definitions;
import dev.playground.process.core.domain.port.out.Grants;
import dev.playground.process.core.domain.port.out.Versions;
import dev.playground.process.graph.domain.model.Graph;
import dev.playground.process.graph.domain.model.Node;
import dev.playground.process.graph.domain.model.PublishedGraphs;
import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Valida o grafo em edição: os problemas do nível raiz e, por subprocesso,
 * os do canvas de dentro, para o editor mostrá-los sem outro pedido.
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
  private final GraphValidator validator;

  public ValidateProcess(Grants grants, Definitions definitions,
      Versions versions, GraphValidator validator) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.definitions = Objects.requireNonNull(definitions, "definitions");
    this.versions = Objects.requireNonNull(versions, "versions");
    this.validator = Objects.requireNonNull(validator, "validator");
  }

  public Uni<Result> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(ProcessPermission.READ))
        .flatMap(granted -> ProcessLookup.require(definitions,
            command.workspace(), command.process()))
        .flatMap(found -> CalledVersions.of(versions, command.workspace(),
            command.document().graph()))
        .map(published -> validate(command.document().graph(), published));
  }

  private Result validate(Graph graph, PublishedGraphs published) {
    List<Level> levels = new ArrayList<>();
    collectLevels(graph, List.of(), published, levels);
    return new Result(validator.validate(graph, published), levels);
  }

  private void collectLevels(Graph graph, List<String> parent,
      PublishedGraphs published, List<Level> levels) {
    for (Node node : graph.nodes()) {
      Graph inner = node.data().process();
      if (inner == null) {
        continue;
      }
      List<String> path = new ArrayList<>(parent);
      path.add(node.id());
      levels.add(new Level(path,
          validator.validateLevel(inner, node, published)));
      collectLevels(inner, path, published, levels);
    }
  }
}
