package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.List;

/** Montagem curta dos nós que os testes da execução usam. */
public final class RunGraphs {

  private RunGraphs() {
  }

  public static Node task(String id) {
    return node(id, NodeKind.TASK);
  }

  public static Node withFields(Node node, StepField... fields) {
    return node.with(NodeField.FIELDS, List.of(fields));
  }

  public static StepField field(String id, String type) {
    return StepField.of(id, "Campo " + id, type);
  }

  public static StepField required(String id, String type) {
    return new StepField(id, "Campo " + id, type, true, null, null, null);
  }

  public static StepField choice(String id, String... options) {
    return field(id, StepField.CHOICE).withOptions(List.of(options));
  }

  public static StepField list(String id, String itemType) {
    return field(id, StepField.LIST).withItemType(itemType);
  }

  /** O Laço com o máximo de passagens. */
  public static Node loop(String id, int maxPasses) {
    return node(id, NodeKind.LOOP).with(NodeField.MAX_PASSES,
        (double) maxPasses);
  }

  public static Branch branch(String id, String condition) {
    return new Branch(id, "Ramo " + id, condition, null);
  }

  public static Node gateway(String id, NodeKind kind, Branch... branches) {
    return node(id, kind).with(NodeField.BRANCHES, List.of(branches));
  }

  public static Node automatic(Node gateway) {
    return gateway.with(NodeField.AUTOMATIC, true);
  }

  public static Node split(String id, String... branchIds) {
    return node(id, NodeKind.PARALLEL_SPLIT).with(NodeField.BRANCHES,
        TestGraphs.branches(branchIds));
  }

  public static Node exception(String id, String parentId) {
    return node(id, NodeKind.EXCEPTION).attachedTo(parentId);
  }

  public static Node timeout(String id, String parentId, Duration timeout) {
    return exception(id, parentId).with(NodeField.EXCEPTION_TRIGGER, "timeout")
        .with(NodeField.TIMEOUT, timeout);
  }

  public static Node subprocess(String id, Graph inner) {
    return node(id, NodeKind.SUBPROCESS).with(NodeField.PROCESS, inner);
  }

  public static Duration hours(int amount) {
    return new Duration(amount, "hours");
  }

  public static RunLevel plan(Graph graph) {
    return RunLevel.of(graph, PublishedGraphs.none(), Semantics.CURRENT);
  }
}
