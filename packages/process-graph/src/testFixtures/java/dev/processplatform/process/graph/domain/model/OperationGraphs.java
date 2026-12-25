package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

/** As interfaces de serviço dos testes, sobre as mensagens da correlação. */
public final class OperationGraphs {

  /** Recebe o pedido, responde com o pagamento e pode falhar. */
  public static final String LOOKUP = "op-consultar";
  /** Recebe o cancelamento e não responde. */
  public static final String NOTIFY = "op-avisar";
  public static final String ORDERS = "if-pedidos";

  /** A atividade com os campos e o erro do contrato de {@link #LOOKUP}. */
  public static final ActivityType ORDER_LOOKUP = new ActivityType(
      new ActivityRef("order.lookup", 1), "Consulta de pedido",
      ActivityCategory.REQUEST, "http",
      List.of(
          ActivityField.of("numero", "Número", ActivityField.Type.NUMBER,
              true),
          ActivityField.of("cliente", "Cliente", ActivityField.Type.TEXT,
              false)),
      List.of(
          ActivityField.of("codigo", "Código", ActivityField.Type.NUMBER,
              false),
          ActivityField.of("loja", "Loja", ActivityField.Type.TEXT, false)),
      List.of("order_not_found"));

  private OperationGraphs() {
  }

  /** A interface dos pedidos, com as duas operações. */
  public static Declarations declarations() {
    return offering(List.of(),
        declared(ORDERS, "Pedidos",
            operation(LOOKUP, "Consultar", "pedido", "pago", "sem-pedido"),
            operation(NOTIFY, "Avisar", "cancelado", null)));
  }

  /**
   * As mensagens e a chave do pedido, o erro {@code sem-pedido} e as
   * interfaces dadas; {@code supported} são as que o processo oferece.
   */
  public static Declarations offering(List<String> supported,
      InterfaceDeclaration... interfaces) {
    Declarations base = CorrelationGraphs.orderOnly();
    ErrorDeclaration missing = new ErrorDeclaration("sem-pedido",
        "Pedido inexistente", "order_not_found", null, List.of(), Map.of());
    return new Declarations(base.itemDefinitions(), List.of(missing),
        List.of(), List.of(), List.of(), base.messages(),
        base.correlationProperties(), base.correlationKeys(), List.of(),
        List.of(interfaces), supported);
  }

  public static InterfaceDeclaration declared(String id, String name,
      OperationDeclaration... operations) {
    return new InterfaceDeclaration(id, name, List.of(operations), List.of(),
        Map.of());
  }

  public static OperationDeclaration operation(String id, String name,
      String inMessageRef, String outMessageRef, String... errorRefs) {
    return new OperationDeclaration(id, name, inMessageRef, outMessageRef,
        List.of(errorRefs), List.of(), Map.of());
  }

  /** O bloco com a atividade da consulta e a operação escolhida. */
  public static Node calling(String id, NodeKind kind, String operationRef,
      String... inputs) {
    return TestActivities.block(id, kind, ORDER_LOOKUP, "c-erp", inputs)
        .with(NodeField.OPERATION_REF, operationRef);
  }

  /** A definição de mensagem com a operação escolhida. */
  public static EventDefinition.MessageDefinition defining(String id,
      String messageRef, String operationRef) {
    return new EventDefinition.MessageDefinition(id, messageRef, operationRef,
        List.of(), Map.of());
  }

  /** O catálogo inicial e a consulta de pedido. */
  public static ActivityTypes catalog() {
    return ActivityTypes.of(List.of(TestActivities.HTTP_REQUEST,
        TestActivities.EMAIL_SEND, ORDER_LOOKUP));
  }
}
