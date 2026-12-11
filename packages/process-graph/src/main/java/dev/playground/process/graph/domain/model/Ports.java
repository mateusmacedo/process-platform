package dev.playground.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** As portas dos nós: os ids fixos e as saídas reais de cada nó. */
public final class Ports {

  /** Id da entrada de cada nó que aceita ligação. */
  public static final String INPUT = "in";
  /** Id da saída dos nós de saída única. */
  public static final String SINGLE_OUTPUT = "out";
  public static final String RECEIVED = "received";
  public static final String EXPIRED = "expired";
  public static final String APPROVED = "approved";
  public static final String REJECTED = "rejected";

  private static final String ERROR_TRIGGER = "error";
  private static final String TIMEOUT_TRIGGER = "timeout";
  private static final String DEFAULT_EXCEPTION_TRIGGER = ERROR_TRIGGER;
  private static final Map<String, String> EXCEPTION_LABEL = Map.of(
      ERROR_TRIGGER, "Erro técnico", TIMEOUT_TRIGGER, "Tempo esgotado");

  private Ports() {
  }

  /** As saídas reais do nó, na ordem da tela. */
  public static List<OutputPort> outputsOf(Node node) {
    return switch (node.type().output()) {
      case SINGLE -> List.of(singleOutput(node));
      case BRANCHES -> branchOutputs(node);
      case EVENTS -> eventOutputs(node);
      case VERDICTS -> verdictOutputs();
      case NONE -> List.of();
    };
  }

  public static List<String> outputIdsOf(Node node) {
    List<String> ids = new ArrayList<>();
    for (OutputPort port : outputsOf(node)) {
      ids.add(port.id());
    }
    return ids;
  }

  private static OutputPort singleOutput(Node node) {
    if (node.kind() != NodeKind.EXCEPTION) {
      return new OutputPort(SINGLE_OUTPUT, PortMeaning.NEXT, null);
    }
    String trigger = node.data().text(NodeField.EXCEPTION_TRIGGER);
    String label = EXCEPTION_LABEL.get(trigger == null
        ? DEFAULT_EXCEPTION_TRIGGER
        : trigger);
    return new OutputPort(SINGLE_OUTPUT, PortMeaning.EXCEPTION, label);
  }

  private static List<OutputPort> branchOutputs(Node node) {
    PortMeaning meaning = node.kind() == NodeKind.PARALLEL_SPLIT
        ? PortMeaning.PARALLEL
        : PortMeaning.CONDITION;
    List<OutputPort> ports = new ArrayList<>();
    for (Branch branch : node.data().branches()) {
      ports.add(new OutputPort(branch.id(), meaning, branch.label()));
    }
    return ports;
  }

  private static List<OutputPort> eventOutputs(Node node) {
    List<OutputPort> ports = new ArrayList<>();
    ports.add(new OutputPort(RECEIVED, PortMeaning.RECEIVED,
        "Evento recebido"));
    if (node.data().has(NodeField.DEADLINE)) {
      ports.add(new OutputPort(EXPIRED, PortMeaning.EXPIRED,
          "Prazo expirado"));
    }
    return ports;
  }

  /** A favorável vem primeiro. */
  private static List<OutputPort> verdictOutputs() {
    return List.of(new OutputPort(APPROVED, PortMeaning.APPROVED, "Aprovado"),
        new OutputPort(REJECTED, PortMeaning.REJECTED, "Rejeitado"));
  }
}
