package dev.processplatform.process.graph.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O que pode ficar na ponta de um fluxo de mensagem, o {@code InteractionNode}
 * do BPMN: o participante, na borda do Pool, ou uma atividade ou um evento do
 * processo dele.
 *
 * <p>
 * NOTE: a interface não tem método nem atributo, como na especificação (seção
 * 9.3.1): cada caso traz os próprios.
 */
public sealed interface InteractionNode
    permits Participant, InteractionNode.FlowElement {

  /**
   * A atividade ou o evento da ponta, com o endereço dele no processo do
   * participante.
   */
  record FlowElement(String elementRef, Node node) implements InteractionNode {

    public FlowElement {
      Objects.requireNonNull(elementRef, "elementRef");
      Objects.requireNonNull(node, "node");
      if (!connects(node)) {
        throw new IllegalArgumentException(
            "o tipo não se liga a fluxo de mensagem: " + node.kind().value());
      }
    }

    /**
     * O nó como ponta de fluxo de mensagem, ou vazio quando o tipo dele não se
     * liga a nenhum (gateway, artefato, temporizador e Laço).
     */
    public static Optional<InteractionNode> of(String elementRef, Node node) {
      return connects(node)
          ? Optional.of(new FlowElement(elementRef, node))
          : Optional.empty();
    }

    private static boolean connects(Node node) {
      return node.type().messageFlowSide() != MessageFlowSide.NONE;
    }
  }
}
