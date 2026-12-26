package dev.processplatform.process.graph.domain.model;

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
  /** Saída do Laço enquanto há passagem: repetir o ciclo. */
  public static final String NEXT = "next";
  /** Saída do Laço quando as passagens acabam. */
  public static final String EXHAUSTED = "exhausted";

  private static final String ERROR_TRIGGER = "error";
  private static final String TIMEOUT_TRIGGER = "timeout";
  private static final String DEFAULT_EXCEPTION_TRIGGER = ERROR_TRIGGER;
  private static final Map<String, String> EXCEPTION_LABEL = Map.of(
      ERROR_TRIGGER, "Erro técnico", TIMEOUT_TRIGGER, "Tempo esgotado");
  private static final OutputPort RECEIVED_OUTPUT = new OutputPort(RECEIVED,
      PortMeaning.RECEIVED, "Evento recebido");

  private Ports() {
  }

  /**
   * As saídas reais do nó, na ordem da tela: as do modo de saída e, por
   * último, as do catálogo que só existem com um campo preenchido. A etapa que
   * se repete tem uma saída só, porque segue uma vez pelo conjunto.
   */
  public static List<OutputPort> outputsOf(Node node) {
    if (RepeatedSteps.isRepeated(node)) {
      return List.of(singleOutput(node));
    }
    List<OutputPort> ports = new ArrayList<>(modeOutputs(node));
    ports.addAll(presentOutputs(node));
    return ports;
  }

  public static List<String> outputIdsOf(Node node) {
    List<String> ids = new ArrayList<>();
    for (OutputPort port : outputsOf(node)) {
      ids.add(port.id());
    }
    return ids;
  }

  private static List<OutputPort> modeOutputs(Node node) {
    return switch (node.type().output()) {
      case SINGLE -> List.of(singleOutput(node));
      case BRANCHES -> branchOutputs(node);
      case EVENTS -> List.of(RECEIVED_OUTPUT);
      case VERDICTS -> verdictOutputs();
      case PASSES -> loopOutputs();
      case NONE -> List.of();
    };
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

  /**
   * As portas do catálogo condicionadas a um campo, como a do prazo
   * expirado, que só existe com o prazo preenchido.
   */
  private static List<OutputPort> presentOutputs(Node node) {
    List<OutputPort> ports = new ArrayList<>();
    for (PortSpec spec : node.type().outputPorts()) {
      NodeField field = spec.presentWith();
      if (field != null && node.data().has(field)
          && !replacedByExpiryPolicy(node, field)) {
        ports.add(new OutputPort(spec.id(), spec.meaning(), spec.label()));
      }
    }
    return ports;
  }

  /**
   * WHY: com a política de abrir incidente ou de reatribuir, o prazo de
   * atendimento vencido não segue por saída nenhuma (ADR 0043).
   */
  private static boolean replacedByExpiryPolicy(Node node, NodeField field) {
    return field == NodeField.DUE_IN
        && ExpiryPolicy.of(node.data()) != ExpiryPolicy.EXPIRED_PATH;
  }

  /** Repetir vem primeiro; o limite atingido, depois. */
  private static List<OutputPort> loopOutputs() {
    return List.of(new OutputPort(NEXT, PortMeaning.NEXT, "Repetir"),
        new OutputPort(EXHAUSTED, PortMeaning.EXHAUSTED, "Limite atingido"));
  }

  /** A favorável vem primeiro. */
  static List<OutputPort> verdictOutputs() {
    return List.of(new OutputPort(APPROVED, PortMeaning.APPROVED, "Aprovado"),
        new OutputPort(REJECTED, PortMeaning.REJECTED, "Rejeitado"));
  }
}
