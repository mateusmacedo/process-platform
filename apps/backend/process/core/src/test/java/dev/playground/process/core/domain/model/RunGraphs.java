package dev.playground.process.core.domain.model;

import static dev.playground.process.core.domain.model.TestGraphs.node;

import java.util.List;

/** Montagem curta dos nós que os testes da execução usam. */
final class RunGraphs {

  private RunGraphs() {
  }

  static Node task(String id) {
    return node(id, NodeKind.TASK);
  }

  static Node withFields(Node node, StepField... fields) {
    return node.with(NodeField.FIELDS, List.of(fields));
  }

  static StepField field(String id, String type) {
    return StepField.of(id, "Campo " + id, type);
  }

  static StepField required(String id, String type) {
    return new StepField(id, "Campo " + id, type, true, null, null, null);
  }

  static StepField choice(String id, String... options) {
    return field(id, StepField.CHOICE).withOptions(List.of(options));
  }

  static Branch branch(String id, String condition) {
    return new Branch(id, "Ramo " + id, condition, null);
  }

  static Node gateway(String id, NodeKind kind, Branch... branches) {
    return node(id, kind).with(NodeField.BRANCHES, List.of(branches));
  }

  static Node automatic(Node gateway) {
    return gateway.with(NodeField.AUTOMATIC, true);
  }

  static Node split(String id, String... branchIds) {
    return node(id, NodeKind.PARALLEL_SPLIT).with(NodeField.BRANCHES,
        TestGraphs.branches(branchIds));
  }

  static Node exception(String id, String parentId) {
    return node(id, NodeKind.EXCEPTION).attachedTo(parentId);
  }

  static Node timeout(String id, String parentId, Duration timeout) {
    return exception(id, parentId).with(NodeField.EXCEPTION_TRIGGER, "timeout")
        .with(NodeField.TIMEOUT, timeout);
  }

  static Node subprocess(String id, Graph inner) {
    return node(id, NodeKind.SUBPROCESS).with(NodeField.PROCESS, inner);
  }

  static Duration hours(int amount) {
    return new Duration(amount, "hours");
  }

  static RunLevel plan(Graph graph) {
    return RunLevel.of(graph, PublishedGraphs.none());
  }
}
