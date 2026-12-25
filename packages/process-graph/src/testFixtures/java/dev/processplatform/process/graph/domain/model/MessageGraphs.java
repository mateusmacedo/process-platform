package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Os desenhos com mensagem dos testes do interpretador e da suíte. */
public final class MessageGraphs {

  public static final String ORDER = "pedido.recebido";
  public static final String CANCELLED = "pedido.cancelado";

  private MessageGraphs() {
  }

  /**
   * A mensagem do pedido ({@code pedido}), com a estrutura da carga, e a do
   * cancelamento ({@code cancelado}), sem ela.
   */
  public static Declarations declarations() {
    ItemDeclaration order = new ItemDeclaration("item-pedido",
        ItemDeclaration.Kind.INFORMATION, false,
        new ItemDeclaration.Structure(List.of(
            ActivityField.of("numero", "Número", ActivityField.Type.NUMBER,
                true),
            ActivityField.of("cliente", "Cliente", ActivityField.Type.TEXT,
                false))),
        List.of(), Map.of());
    return declaring(List.of(order), message("pedido", ORDER, "item-pedido"),
        message("cancelado", CANCELLED, null));
  }

  public static Declarations declaring(List<ItemDeclaration> items,
      MessageDeclaration... messages) {
    return new Declarations(items, List.of(), List.of(), List.of(), List.of(),
        List.of(messages));
  }

  public static MessageDeclaration message(String id, String name,
      String itemRef) {
    return new MessageDeclaration(id, name, itemRef, List.of(), Map.of());
  }

  /** O nó que envia ou captura a mensagem por uma definição de evento. */
  public static Node defining(Node node, String messageId) {
    return node.with(NodeField.EVENT_DEFINITIONS, List.of(
        EventDefinition.MessageDefinition.of("def-" + node.id(), messageId)));
  }

  /** O fim ou o evento intermediário que envia a mensagem. */
  public static Node throwing(String id, NodeKind kind, String messageId) {
    return defining(node(id, kind), messageId);
  }

  public static Node waiting(String id, String messageId) {
    return defining(node(id, NodeKind.WAIT_EVENT), messageId);
  }

  public static Node catching(String id, String parentId, String messageId) {
    return defining(RunGraphs.exception(id, parentId), messageId);
  }

  /** A tarefa de envio, com pares de campo e expressão. */
  public static Node sending(String id, String messageId, String... inputs) {
    return node(id, NodeKind.SEND_MESSAGE)
        .with(NodeField.MESSAGE_REF, messageId)
        .with(NodeField.INPUT_MAPPINGS, TestActivities.mappings(inputs));
  }

  public static Node receiving(String id, String messageId) {
    return node(id, NodeKind.RECEIVE_TASK).with(NodeField.MESSAGE_REF,
        messageId);
  }

  /** A tarefa de recebimento que guarda a carga na chave. */
  public static Node receiving(String id, String messageId, String key) {
    return receiving(id, messageId).with(NodeField.OUTPUT_KEY, key);
  }

  /** Os nós em sequência, do Início ao Fim, ou ao Fim que o último já é. */
  public static Graph sequence(Node... middle) {
    List<Node> nodes = new ArrayList<>();
    nodes.add(node("s", NodeKind.START));
    nodes.addAll(List.of(middle));
    if (nodes.getLast().kind() != NodeKind.END) {
      nodes.add(end("e"));
    }
    List<Edge> edges = new ArrayList<>();
    for (int index = 1; index < nodes.size(); index++) {
      edges.add(SignalGraphs.leaving(nodes.get(index - 1),
          nodes.get(index).id()));
    }
    return graph(nodes, edges).withDeclarations(declarations());
  }

  /**
   * A etapa guardada pelas bordas entre o Início e a tarefa "after"; cada
   * borda leva à tarefa "r-" mais o id dela.
   */
  public static Graph guarded(Node middle, Node... boundaries) {
    return ErrorGraphs.guarded(middle, boundaries)
        .withDeclarations(declarations());
  }

  /** Os caminhos de uma abertura paralela, cada um até o próprio Fim. */
  @SafeVarargs
  public static Graph parallel(List<Node>... paths) {
    return SignalGraphs.parallel(paths).withDeclarations(declarations());
  }
}
