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
   * A tarefa de envio que leva a mensagem a uma operação de serviço, pela
   * atividade do bloco, em vez de a plataforma a publicar.
   */
  public static boolean callsOperation(Node node) {
    return node.kind() == NodeKind.SEND_MESSAGE
        && OperationRefs.chosenBy(node).map(OperationRefs::originOf)
            .filter(origin -> origin != OperationRefs.Origin.PLATFORM)
            .isPresent();
  }

  /** A tarefa de envio cuja mensagem a própria plataforma publica. */
  public static boolean sentByPlatform(Node node) {
    return sendsMessage(node) && !callsOperation(node);
  }

  /**
   * A mensagem que a tarefa de envio leva: a que ela refere ou, sem uma, a de
   * entrada da operação declarada que ela chama.
   */
  public static Optional<MessageDeclaration> sentBy(Node node,
      Declarations declarations) {
    if (sendsMessage(node)) {
      return messageOf(node, declarations);
    }
    return callsOperation(node)
        ? OperationRefs.chosenBy(node).flatMap(declarations::operation)
            .map(OperationDeclaration::inMessageRef)
            .flatMap(declarations::message)
        : Optional.empty();
  }

  /**
   * O envio que a própria plataforma publica na semântica dada, sem atividade
   * do catálogo nem pessoa.
   */
  public static boolean publishes(Node node, Semantics semantics) {
    return semantics.runsMessageEvents() && sentByPlatform(node);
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
