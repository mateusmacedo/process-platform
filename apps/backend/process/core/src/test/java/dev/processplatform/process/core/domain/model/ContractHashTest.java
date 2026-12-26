package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ContractGraphs;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.OperationGraphs;
import dev.processplatform.process.graph.domain.model.SoapBinding;

class ContractHashTest {

  private static Declarations offeringOrders(InterfaceDeclaration declared) {
    return new Declarations(List.of(), List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(), List.of(),
        List.of(declared), List.of(OperationGraphs.ORDERS));
  }

  private static String textOf(Declarations declarations) {
    return CanonicalGraph
        .text(Graph.empty().withDeclarations(declarations));
  }

  private static void assertContains(String text, String part) {
    assertTrue(text.contains(part), () -> "sem [" + part + "] em " + text);
  }

  /**
   * O resumo foi calculado à mão, da forma canônica de antes dos contratos
   * importados: as versões já publicadas com interfaces continuam com o mesmo.
   */
  @Test
  void keepsTheHashOfAProcessPublishedWithoutAnImportedContract() {
    InterfaceDeclaration orders = OperationGraphs.declared(
        OperationGraphs.ORDERS, "Pedidos",
        OperationGraphs.operation(OperationGraphs.LOOKUP, "Consultar",
            "pedido", "pago", "sem-pedido"),
        OperationGraphs.operation(OperationGraphs.NOTIFY, "Avisar", "pedido",
            null));

    Graph graph = Graph.empty().withDeclarations(offeringOrders(orders));

    assertEquals(
        "{\"declarations\":{\"errors\":[],\"eventDefinitions\":[],"
            + "\"interfaces\":[{\"id\":\"if-pedidos\",\"name\":\"Pedidos\","
            + "\"operations\":[{\"errorRefs\":[\"sem-pedido\"],"
            + "\"id\":\"op-consultar\",\"inMessageRef\":\"pedido\","
            + "\"name\":\"Consultar\",\"outMessageRef\":\"pago\"},"
            + "{\"errorRefs\":[],\"id\":\"op-avisar\","
            + "\"inMessageRef\":\"pedido\",\"name\":\"Avisar\"}]}],"
            + "\"itemDefinitions\":[],"
            + "\"supportedInterfaceRefs\":[\"if-pedidos\"]},\"edges\":[],"
            + "\"format\":1,\"lanes\":[],\"nodes\":[]}",
        CanonicalGraph.text(graph));
    assertEquals(
        "c6d3a1f54735b8f76dd04a7685fe83f8191fb541bb53bd363276cd9e3a964c58",
        GraphHash.of(graph).value());
  }

  @Test
  void writesTheEndPointTheContractAndTheHttpBinding() {
    String text = textOf(ContractGraphs.declarations());

    assertContains(text, "\"endPoints\":[{\"connectionId\":\"con-estoque\","
        + "\"id\":\"ep-estoque\",\"name\":\"Estoque\"}]");
    assertContains(text, "\"serviceContracts\":[{\"bindings\":[{"
        + "\"http\":{\"contentType\":\"application/json\","
        + "\"faults\":[{\"errorRef\":\"err-sem-saldo\",\"status\":409}],"
        + "\"input\":[{\"field\":\"codigo\",\"in\":\"path\","
        + "\"name\":\"codigo\"},{\"field\":\"deposito\",\"in\":\"query\","
        + "\"name\":\"warehouse-id\"},{\"field\":\"quantidade\","
        + "\"in\":\"body\",\"name\":\"quantity\"}],\"method\":\"POST\","
        + "\"output\":[{\"field\":\"reserva\",\"name\":\"reservationId\"},"
        + "{\"field\":\"validade\",\"name\":\"expiresAt\"}],"
        + "\"path\":\"/produtos/{codigo}/reservas\"},"
        + "\"id\":\"bd-reservar\","
        + "\"sourceKey\":\"POST /produtos/{codigo}/reservas\","
        + "\"transport\":\"http\"},");
    assertContains(text, "\"endPointRef\":\"ep-estoque\","
        + "\"id\":\"ct-estoque\",\"name\":\"API de estoque\","
        + "\"source\":{\"format\":\"openapi\",\"title\":\"Estoque\","
        + "\"version\":\"2.3.0\"}}]");
  }

  @Test
  void writesTheSoapBindingWithTheElementsInOrder() {
    String text = textOf(ContractGraphs.declarations());

    assertContains(text, "{\"id\":\"bd-saldo\",\"soap\":{"
        + "\"action\":\"urn:estoque/ConsultarSaldo\",\"faults\":[{"
        + "\"element\":{\"name\":\"ProdutoInexistente\","
        + "\"namespace\":\"urn:estoque\"},\"errorRef\":\"err-produto\"}],"
        + "\"input\":{\"element\":{\"name\":\"ConsultarSaldo\","
        + "\"namespace\":\"urn:estoque\"},\"parts\":[{\"name\":\"Codigo\","
        + "\"namespace\":\"urn:estoque\",\"path\":\"codigo\"},"
        + "{\"name\":\"Deposito\",\"namespace\":\"urn:estoque\","
        + "\"path\":\"deposito\"}]},\"output\":{\"element\":{"
        + "\"name\":\"ConsultarSaldoResponse\","
        + "\"namespace\":\"urn:estoque\"},\"parts\":[{\"name\":\"Saldo\","
        + "\"namespace\":\"urn:estoque\",\"path\":\"saldo\"}]},"
        + "\"version\":\"1.1\"},"
        + "\"sourceKey\":\"SaldoPort.ConsultarSaldo\","
        + "\"transport\":\"soap\"}");
  }

  @Test
  void writesTheContractOfTheInterfaceAndTheBindingOfTheOperation() {
    String text = textOf(ContractGraphs.declarations());

    assertContains(text, "{\"id\":\"if-estoque\","
        + "\"implementationRef\":\"ct-estoque\",\"name\":\"Estoque\"");
    assertContains(text, "\"id\":\"op-reservar\","
        + "\"implementationRef\":\"bd-reservar\"");
  }

  @Test
  void leavesOutTheMembersThatTheContractDoesNotHave() {
    SoapBinding notify = new SoapBinding(SoapBinding.Version.V1_2, null,
        new SoapBinding.Message(new SoapBinding.ElementName("Avisar", null),
            List.of()),
        null, List.of());

    String text = textOf(ContractGraphs.declaring(notify));

    assertContains(text, "\"soap\":{\"faults\":[],\"input\":{\"element\":{"
        + "\"name\":\"Avisar\"},\"parts\":[]},\"version\":\"1.2\"}");
    assertFalse(text.contains("null"), text);
  }

  @Test
  void aChangeInTheContractChangesTheHash() {
    Declarations before = ContractGraphs.declarations();
    Declarations after = ContractGraphs.withContracts(before,
        List.of(ContractGraphs.endPoint("outra")),
        before.serviceContracts());

    assertNotEquals(GraphHash.of(Graph.empty().withDeclarations(before)),
        GraphHash.of(Graph.empty().withDeclarations(after)));
  }
}
