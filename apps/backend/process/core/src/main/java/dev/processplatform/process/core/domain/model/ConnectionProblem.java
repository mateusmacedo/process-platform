package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.DataObjects;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.InputLimit;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.OutputMode;
import dev.processplatform.process.graph.domain.model.Ports;

/**
 * Por que uma ligação não serve, com o texto do editor
 * ({@code connections.ts}): vale para a validação e para recusar uma ligação
 * nova.
 */
public enum ConnectionProblem {
  UNKNOWN_BLOCK("um dos blocos não existe mais."),
  SELF("o bloco não pode ligar a ele mesmo."),
  NO_OUTPUT("o bloco de origem não tem saída."),
  UNKNOWN_OUTPUT("o ponto de saída não existe mais."),
  NO_INPUT("o bloco de destino não aceita entrada."),
  UNKNOWN_INPUT("o ponto de chegada não é uma entrada do bloco de destino."),
  DUPLICATE("já existe a mesma conexão."),
  OUTPUT_TAKEN("o ponto de saída já está ligado a outro bloco."),
  INPUT_TAKEN("o bloco de destino aceita uma só entrada; para reunir "
      + "caminhos, use uma Convergência."),
  DATA_END("o objeto de dados só se liga a atividades e a eventos."),
  DATA_WRITE_ONLY(
      "este evento só grava dados; a linha sai dele e chega ao objeto."),
  DATA_READ_ONLY(
      "este evento só lê dados; a linha sai do objeto e chega a ele.");

  private final String text;

  ConnectionProblem(String text) {
    this.text = text;
  }

  public String text() {
    return text;
  }

  /**
   * O problema da ligação no nível, sem contar com ela mesma, para ela não
   * colidir consigo; vazio quando ela serve.
   */
  public static Optional<ConnectionProblem> of(Graph graph, Edge edge) {
    Optional<Node> source = graph.node(edge.source());
    Optional<Node> target = graph.node(edge.target());
    if (source.isEmpty() || target.isEmpty()) {
      return Optional.of(UNKNOWN_BLOCK);
    }
    if (DataObjects.link(source.get(), target.get())) {
      return DataLinks.problem(graph, edge, source.get(), target.get());
    }
    return endsProblem(source.get(), target.get(), edge)
        .or(() -> crowdingProblem(DataObjects.flowOf(graph), edge,
            source.get(), target.get()));
  }

  private static Optional<ConnectionProblem> endsProblem(Node source,
      Node target, Edge edge) {
    if (source.id().equals(target.id())) {
      return Optional.of(SELF);
    }
    if (source.type().output() == OutputMode.NONE) {
      return Optional.of(NO_OUTPUT);
    }
    if (!Ports.outputIdsOf(source).contains(edge.outputPort())) {
      return Optional.of(UNKNOWN_OUTPUT);
    }
    if (target.type().input() == InputLimit.NONE) {
      return Optional.of(NO_INPUT);
    }
    if (!Ports.INPUT.equals(edge.inputPort())) {
      return Optional.of(UNKNOWN_INPUT);
    }
    return Optional.empty();
  }

  private static Optional<ConnectionProblem> crowdingProblem(Graph graph,
      Edge edge, Node source, Node target) {
    List<Edge> sameOutput = new ArrayList<>();
    boolean targetTaken = false;
    for (Edge other : graph.edges()) {
      if (other.id().equals(edge.id())) {
        continue;
      }
      if (other.source().equals(edge.source())
          && other.outputPort().equals(edge.outputPort())) {
        sameOutput.add(other);
      }
      if (other.target().equals(target.id())) {
        targetTaken = true;
      }
    }
    for (Edge other : sameOutput) {
      if (other.target().equals(target.id())) {
        return Optional.of(DUPLICATE);
      }
    }
    if (!sameOutput.isEmpty() && !source.type().leavesByEveryLink()) {
      return Optional.of(OUTPUT_TAKEN);
    }
    if (target.type().input() == InputLimit.ONE && targetTaken) {
      return Optional.of(INPUT_TAKEN);
    }
    return Optional.empty();
  }
}
