package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * O processo de compra dos testes: o pedido, a decisão pelo valor, a aprovação
 * da diretoria acima dele e o pagamento, onde os dois caminhos se reúnem.
 *
 * <pre>
 * inicio -> pedido -> decisao -(alto)-> diretoria -(approved)-> reune
 *                       |                   +-----(rejected)-> recusado
 *                       +-----(normal)-> reune -> pagamento -> fim
 * </pre>
 */
public final class Purchase {

  public static final String START = "inicio";
  public static final String REQUEST = "pedido";
  public static final String DECISION = "decisao";
  public static final String APPROVAL = "diretoria";
  public static final String MERGE = "reune";
  public static final String PAYMENT = "pagamento";
  public static final String REFUSED = "recusado";
  public static final String END = "fim";

  public static final String HIGH = "alto";
  public static final String NORMAL = "normal";

  public static final String AMOUNT = "campo-valor";
  public static final String URGENT = "campo-urgente";
  public static final String REASON = "campo-justificativa";

  private Purchase() {
  }

  /** O desenho inteiro, com a aprovação só no caminho do valor alto. */
  public static Graph graph() {
    return Graph.of(nodes(), links());
  }

  /** O desenho em que todo pedido passa pela diretoria. */
  public static Graph approvedAlways() {
    List<Edge> links = new ArrayList<>();
    links.add(link(START, "out", REQUEST));
    links.add(link(REQUEST, "out", APPROVAL));
    links.add(link(APPROVAL, "approved", MERGE));
    links.add(link(APPROVAL, "rejected", REFUSED));
    links.add(link(MERGE, "out", PAYMENT));
    links.add(link(PAYMENT, "out", END));
    List<Node> nodes = nodes();
    nodes.removeIf(node -> node.id().equals(DECISION));
    return Graph.of(nodes, links);
  }

  public static List<StepField> requestFields() {
    return List.of(
        new StepField(AMOUNT, "Valor", "number", true, null, "valor", null,
            null, null, null, null),
        new StepField(URGENT, "Urgente", "checkbox", false, null, "urgente",
            null, null, null, null, null),
        new StepField(REASON, "Justificativa", "long-text", false, null,
            "justificativa", null, null, "formulario.urgente == true", null,
            null));
  }

  public static Edge link(String source, String port, String target) {
    return Edge.of(source + "-" + port, source, port, target);
  }

  private static List<Node> nodes() {
    List<Node> nodes = new ArrayList<>();
    nodes.add(Node.of(START, NodeKind.START, "Início"));
    nodes.add(Node.of(REQUEST, NodeKind.HUMAN_TASK, "Pedido")
        .with(NodeField.FIELDS, requestFields()));
    nodes.add(Node.of(DECISION, NodeKind.DECISION, "Valor alto?")
        .with(NodeField.BRANCHES, List.of(
            new Branch(HIGH, "Acima do limite", "etapas.pedido.valor > 1000",
                "Compra que pede a diretoria"),
            new Branch(NORMAL, "Dentro do limite", null, null)))
        .with(NodeField.DEFAULT_BRANCH_ID, NORMAL));
    nodes.add(Node.of(APPROVAL, NodeKind.APPROVAL, "Diretoria"));
    nodes.add(Node.of(MERGE, NodeKind.MERGE, "Convergência"));
    nodes.add(Node.of(PAYMENT, NodeKind.HUMAN_TASK, "Pagamento"));
    nodes.add(Node.of(REFUSED, NodeKind.END, "Recusado"));
    nodes.add(Node.of(END, NodeKind.END, "Fim"));
    return nodes;
  }

  private static List<Edge> links() {
    return List.of(link(START, "out", REQUEST),
        link(REQUEST, "out", DECISION), link(DECISION, HIGH, APPROVAL),
        link(DECISION, NORMAL, MERGE), link(APPROVAL, "approved", MERGE),
        link(APPROVAL, "rejected", REFUSED), link(MERGE, "out", PAYMENT),
        link(PAYMENT, "out", END));
  }
}
