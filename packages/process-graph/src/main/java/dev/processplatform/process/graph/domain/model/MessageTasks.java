package dev.processplatform.process.graph.domain.model;

import java.util.Optional;

/**
 * A tarefa de envio e a de recebimento, que referem a mensagem direto no nó, e
 * não por uma definição de evento, e os dados que cada uma leva ou guarda.
 */
public final class MessageTasks {

  private MessageTasks() {
  }

  /** A mensagem escrita no nó, declarada ou não; vazio nos demais tipos. */
  public static Optional<String> messageRefOf(Node node) {
    boolean refers = node.kind() == NodeKind.SEND_MESSAGE
        || node.kind() == NodeKind.RECEIVE_TASK;
    return refers
        ? Optional
            .ofNullable(RunStep.filled(node.data().text(NodeField.MESSAGE_REF)))
        : Optional.empty();
  }

  /** A mensagem que o nó refere, vazio sem uma declarada. */
  public static Optional<MessageDeclaration> messageOf(Node node,
      Declarations declarations) {
    return messageRefOf(node).flatMap(declarations::message);
  }

  /** A tarefa de envio que refere uma mensagem, em vez de uma atividade. */
  public static boolean sendsMessage(Node node) {
    return node.kind() == NodeKind.SEND_MESSAGE
        && messageRefOf(node).isPresent();
  }

  /**
   * O envio que a própria plataforma publica na semântica dada, sem atividade
   * do catálogo nem pessoa.
   */
  public static boolean publishes(Node node, Semantics semantics) {
    return semantics.runsMessageEvents() && sendsMessage(node);
  }

  /**
   * A chave em que a tarefa de recebimento guarda a carga, o Data Output dela;
   * vazio sem uma que sirva, e então a carga não sai da tarefa.
   */
  public static Optional<String> outputKeyOf(Node node) {
    if (node.kind() != NodeKind.RECEIVE_TASK) {
      return Optional.empty();
    }
    return Optional
        .ofNullable(RunStep.filled(node.data().text(NodeField.OUTPUT_KEY)))
        .filter(DataKeys::isDataKey);
  }
}
