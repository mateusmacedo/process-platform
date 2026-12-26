package dev.processplatform.run.core.domain.model;

import java.util.List;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.EventDefinition.TimerDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.Repetition;
import dev.processplatform.process.graph.domain.model.StepField;

/** Grafos mínimos das versões de teste da migração. */
final class MigrationTestGraphs {

  private MigrationTestGraphs() {
  }

  /** Início, uma tarefa humana, Fim. */
  static Graph humanTask() {
    return line(task("t1"));
  }

  /** A tarefa "t1" com a exceção de borda "b1", que leva à tarefa "r". */
  static Graph guardedTask() {
    Node boundary = Node.of("b1", NodeKind.EXCEPTION, "Falhou")
        .attachedTo("t1");
    return Graph.of(
        List.of(start(), task("t1"), boundary, task("r"), end()),
        List.of(link("s", "t1"), link("t1", "e"), link("b1", "r"),
            link("r", "e")));
  }

  /**
   * A tarefa "t1" com duas bordas por tempo, "prazo" e "aviso", e a borda "b1",
   * que só uma pessoa aciona. Cada uma leva à própria tarefa.
   */
  static Graph timedTask() {
    return Graph.of(
        List.of(start(), task("t1"), boundary("prazo", "PT2H"),
            boundary("aviso", "PT1H"),
            Node.of("b1", NodeKind.EXCEPTION, "Falhou").attachedTo("t1"),
            task("r-prazo"), task("r-aviso"), task("r-b1"), end()),
        List.of(link("s", "t1"), link("t1", "e"), link("prazo", "r-prazo"),
            link("aviso", "r-aviso"), link("b1", "r-b1"),
            link("r-prazo", "e"), link("r-aviso", "e"), link("r-b1", "e")));
  }

  private static Node boundary(String id, String duration) {
    return Node.of(id, NodeKind.EXCEPTION, "Borda " + id).attachedTo("t1")
        .with(NodeField.EVENT_DEFINITIONS,
            List.of(TimerDefinition.after("def-" + id, duration)));
  }

  /** Abertura paralela com duas tarefas que se juntam antes do Fim. */
  static Graph parallel() {
    Node split = Node.of("p", NodeKind.PARALLEL_SPLIT, "Abertura paralela")
        .with(NodeField.BRANCHES, List.of(Branch.named("a", "Ramo a"),
            Branch.named("b", "Ramo b")));
    Node join = Node.of("j", NodeKind.PARALLEL_JOIN, "Junção paralela");
    return Graph.of(List.of(start(), split, task("ta"), task("tb"), join,
        end()),
        List.of(link("s", "p"), link("p", "a", "ta"),
            link("p", "b", "tb"), link("ta", "j"), link("tb", "j"),
            link("j", "e")));
  }

  /** Um subprocesso com uma tarefa dentro: a tarefa é "sub/in" no pai. */
  static Graph subprocess() {
    Graph inner = Graph.of(List.of(
        Node.of("is", NodeKind.START, "Início"),
        task("in"),
        Node.of("ie", NodeKind.END, "Fim")
            .with(NodeField.OUTCOME, "completed")),
        List.of(link("is", "in"), link("in", "ie")));
    return line(Node.of("sub", NodeKind.SUBPROCESS, "Subprocesso")
        .with(NodeField.PROCESS, inner));
  }

  /** Início, uma tarefa com um campo número obrigatório, Fim. */
  static Graph form() {
    return line(task("t1").with(NodeField.FIELDS, List.of(
        new StepField("q", "Campo q", "number", true, null, null, null))));
  }

  /** O mesmo formulário com um texto obrigatório que só aparece pela regra. */
  static Graph conditionalForm() {
    return line(task("t1").with(NodeField.FIELDS, List.of(
        new StepField("q", "Campo q", "number", true, null, "quantidade",
            null),
        new StepField("m", "Motivo", "text", true, null, "motivo", null)
            .withVisibleWhen("formulario.quantidade > 10"))));
  }

  /** Início, uma tarefa humana que se repete três vezes, em sequência, Fim. */
  static Graph repeated() {
    return line(Node.of("t1", NodeKind.HUMAN_TASK, "Tarefa t1")
        .with(NodeField.REPETITION, new Repetition("sequential", null,
            new Repetition.Source("count", "3"), null)));
  }

  /** Início, um temporizador de duas horas, Fim. */
  static Graph timer() {
    return line(Node.of("t1", NodeKind.TIMER, "Espera")
        .with(NodeField.DURATION, new Duration(2, "hours")));
  }

  /** Início, uma espera por sinal com o evento "evento-x", Fim. */
  static Graph signal() {
    return line(Node.of("t1", NodeKind.WAIT_EVENT, "Sinal")
        .with(NodeField.EVENT_NAME, "evento-x"));
  }

  /** Início, um nó de junção (não espera), Fim. */
  static Graph merge() {
    return line(Node.of("t1", NodeKind.MERGE, "Convergência"));
  }

  private static Node task(String id) {
    return Node.of(id, NodeKind.TASK, "Tarefa " + id);
  }

  private static Node start() {
    return Node.of("s", NodeKind.START, "Início");
  }

  private static Node end() {
    return Node.of("e", NodeKind.END, "Fim")
        .with(NodeField.OUTCOME, "completed");
  }

  private static Graph line(Node middle) {
    return Graph.of(List.of(start(), middle, end()),
        List.of(link("s", middle.id()), link(middle.id(), "e")));
  }

  private static Edge link(String source, String target) {
    return link(source, Ports.SINGLE_OUTPUT, target);
  }

  private static Edge link(String source, String port, String target) {
    return new Edge(source + "-" + port + "-" + target, source, port, target,
        Ports.INPUT, null);
  }
}
