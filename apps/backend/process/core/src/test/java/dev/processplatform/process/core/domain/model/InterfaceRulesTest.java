package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.declared;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.offering;
import static dev.processplatform.process.graph.domain.model.OperationGraphs.operation;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.InterfaceDeclaration;
import dev.processplatform.process.graph.domain.model.OperationDeclaration;
import dev.processplatform.process.graph.domain.model.OperationGraphs;

class InterfaceRulesTest {

  private static final OperationDeclaration NOTIFY = operation("o", "Avisar",
      "cancelado", null);

  private static List<ValidationIssue> of(
      InterfaceDeclaration... interfaces) {
    return InterfaceRules.of(offering(List.of(), interfaces));
  }

  private static List<ValidationIssue> of(OperationDeclaration... operations) {
    return of(declared("i", "Pedidos", operations));
  }

  @Test
  void acceptsTheInterfacesOfAProcess() {
    assertEquals(List.of(),
        InterfaceRules.of(OperationGraphs.declarations()));
    assertEquals(List.of(), InterfaceRules.of(Declarations.empty()));
    assertEquals(List.of(), InterfaceRules
        .of(offering(List.of("i"), declared("i", "Pedidos", NOTIFY))));
  }

  @Test
  void requiresADistinctNameForEachInterface() {
    List<ValidationIssue> issues = of(declared("a", " ", NOTIFY),
        declared("b", "Pedidos", operation("p", "Avisar", "pedido", null)),
        declared("c", "Pedidos ", operation("q", "Avisar", "pedido", null)));

    assertEquals(
        List.of("missing-interface-name:a", "repeated-interface-name:c"),
        keys(issues));
    assertEquals("Uma interface está sem nome.", issues.get(0).message());
    assertEquals("Mais de uma interface se chama \"Pedidos\".",
        issues.get(1).message());
  }

  @Test
  void requiresAnOperationInTheInterface() {
    assertEquals("A interface \"Pedidos\" precisa de ao menos uma operação.",
        issue(of(declared("i", "Pedidos")), "interface-without-operations:i")
            .message());
  }

  @Test
  void keepsTheIdsOfTheEmbeddedOnesReserved() {
    List<ValidationIssue> issues = of(
        declared("catalog.activities.v1", "Pedidos",
            operation("http.request.v1", "Avisar", "pedido", null),
            operation("platform.message.pedido.v1", "Consultar", "pedido",
                null)));

    assertEquals(List.of("reserved-interface-id:catalog.activities.v1",
        "reserved-operation-id:http.request.v1",
        "reserved-operation-id:platform.message.pedido.v1"), keys(issues));
    assertEquals("O id \"catalog.activities.v1\" da interface \"Pedidos\" é "
        + "reservado às interfaces da plataforma.", issues.get(0).message());
    assertEquals("O id \"http.request.v1\" da operação \"Avisar\" é "
        + "reservado às operações da plataforma.", issues.get(1).message());
  }

  @Test
  void requiresADistinctNameForEachOperationOfAnInterface() {
    List<ValidationIssue> issues = of(operation("a", "", "pedido", null),
        operation("b", "Avisar", "pedido", null),
        operation("c", "Avisar", "pedido", null));

    assertEquals(
        List.of("missing-operation-name:a", "repeated-operation-name:c"),
        keys(issues));
    assertEquals("Uma operação da interface \"Pedidos\" está sem nome.",
        issues.get(0).message());
    assertEquals("Mais de uma operação da interface \"Pedidos\" se chama "
        + "\"Avisar\".", issues.get(1).message());
  }

  @Test
  void requiresExactlyOneKnownInputMessage() {
    List<ValidationIssue> issues = of(operation("a", "Avisar", "", null),
        operation("b", "Consultar", "nada", null));

    assertEquals(
        List.of("missing-operation-input:a", "unknown-operation-input:b"),
        keys(issues));
    assertEquals("A operação \"Avisar\" da interface \"Pedidos\" precisa de "
        + "uma mensagem de entrada.", issues.get(0).message());
    assertEquals("A operação \"Consultar\" da interface \"Pedidos\" refere "
        + "uma mensagem de entrada que não existe.", issues.get(1).message());
  }

  @Test
  void refusesAnUnknownOutputAndUnknownOrRepeatedErrors() {
    List<ValidationIssue> issues = of(
        operation("a", "Avisar", "pedido", "nada", "x", "y"),
        operation("b", "Consultar", "pedido", "pago", "sem-pedido",
            "sem-pedido"));

    assertEquals(List.of("unknown-operation-output:a",
        "unknown-operation-error:a", "repeated-operation-error:b"),
        keys(issues));
    assertEquals("A operação \"Avisar\" da interface \"Pedidos\" refere uma "
        + "mensagem de saída que não existe.", issues.get(0).message());
    assertEquals("A operação \"Avisar\" da interface \"Pedidos\" refere um "
        + "erro que não existe.", issues.get(1).message());
    assertEquals("A operação \"Consultar\" da interface \"Pedidos\" refere o "
        + "mesmo erro mais de uma vez.", issues.get(2).message());
  }

  @Test
  void theProcessOnlyOffersItsOwnInterfacesOnceEach() {
    List<ValidationIssue> issues = InterfaceRules
        .of(offering(List.of("i", "nada", "i", "nada"),
            declared("i", "Pedidos", NOTIFY)));

    assertEquals(
        List.of("unknown-supported-interface:nada",
            "repeated-supported-interface"),
        keys(issues));
    assertEquals("O processo diz oferecer uma interface que não existe.",
        issues.get(0).message());
    assertEquals("O processo diz oferecer a mesma interface mais de uma vez.",
        issues.get(1).message());
  }

  @Test
  void theInterfacesAndTheOperationsShareTheIdsWithTheOtherDeclarations() {
    Graph graph = Graph.empty().withDeclarations(offering(List.of(),
        declared("pedido", "Pedidos", operation("pago", "Avisar", "pedido",
            null))));

    List<String> repeated = keys(DeclarationRules.of(graph)).stream()
        .filter(key -> key.startsWith("duplicate-declaration-id")).toList();

    assertEquals(List.of("duplicate-declaration-id:pedido",
        "duplicate-declaration-id:pago"), repeated);
  }
}
