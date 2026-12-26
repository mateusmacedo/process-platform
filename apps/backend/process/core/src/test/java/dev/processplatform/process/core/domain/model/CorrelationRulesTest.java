package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.declaring;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.key;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.property;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.waiting;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.CorrelationKey;
import dev.processplatform.process.graph.domain.model.CorrelationProperty;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.RetrievalExpression;

class CorrelationRulesTest {

  private final CorrelationRules rules = new CorrelationRules(
      new FakeExpressions());

  private List<ValidationIssue> of(Declarations declarations,
      Node... middle) {
    return rules.of(sequence(middle).withDeclarations(declarations));
  }

  private List<ValidationIssue> of(CorrelationProperty... properties) {
    return rules.of(graph(List.of(), List.of())
        .withDeclarations(declaring(List.of(properties))));
  }

  private List<ValidationIssue> ofPath(String type, String path) {
    return of(property("p", "Número", type,
        RetrievalExpression.of("pedido", path)));
  }

  @Test
  void acceptsAProcessWhoseMessagesCarryTheirKeys() {
    Graph drawn = sequence(sending("m", "pedido", "numero", "1"),
        receiving("r", "pago"))
        .withDeclarations(CorrelationGraphs.orderOnly());

    assertEquals(List.of(),
        new GraphValidator(new FakeExpressions()).validate(drawn));
  }

  @Test
  void thePublicationSeesTheProblemsOfTheKeys() {
    Graph drawn = sequence(receiving("r", "pago"))
        .withDeclarations(declaring(List.of(), key("k", "Vazia")));

    List<ValidationIssue> issues = new GraphValidator(new FakeExpressions())
        .validate(drawn);

    assertEquals(List.of("correlation-key-without-property:k"),
        keys(issues));
    assertTrue(issues.getFirst().isError());
    assertEquals("A chave de correlação \"Vazia\" vale para as mensagens do "
        + "processo e precisa de ao menos uma propriedade.",
        issues.getFirst().message());
  }

  @Test
  void anUnusedKeyMayHaveNoProperty() {
    assertEquals(List.of(),
        of(declaring(List.of(), key("k", "Vazia"))));
  }

  @Test
  void requiresAnExpressionInEachProperty() {
    List<ValidationIssue> issues = of(property("p", null, null));

    assertEquals(List.of("missing-retrieval-expression:p"), keys(issues));
    assertEquals("A propriedade de correlação \"p\" precisa de uma expressão "
        + "que tire o valor de uma mensagem.", issues.getFirst().message());
  }

  @Test
  void requiresAKnownTypeThatIsNotACollection() {
    Declarations known = CorrelationGraphs.declarations();
    ItemDeclaration many = new ItemDeclaration("itens",
        ItemDeclaration.Kind.INFORMATION, true, null, List.of(), Map.of());
    RetrievalExpression whole = RetrievalExpression.of("pedido",
        "mensagem");
    Declarations declarations = new Declarations(
        List.of(known.itemDefinitions().getFirst(), many), List.of(),
        List.of(), List.of(), List.of(), known.messages(),
        List.of(property("a", "A", "inteiro", whole),
            property("b", "B", "itens", whole),
            property("c", "C", "item-pedido", whole)),
        List.of());

    List<ValidationIssue> issues = rules
        .of(graph(List.of(), List.of()).withDeclarations(declarations));

    assertEquals(List.of("unknown-correlation-type:a",
        "collection-correlation-type:b"), keys(issues));
    assertEquals("A propriedade de correlação \"A\" precisa ser texto, "
        + "número, data, verdadeiro/falso ou uma estrutura de dados do "
        + "processo.", issues.getFirst().message());
  }

  @Test
  void refusesATypeWithAGroupOrAListBecauseTheKeyWouldLoseThem() {
    Declarations known = CorrelationGraphs.declarations();
    ItemDeclaration nested = TestStructures.item("pedido-inteiro",
        TestStructures.text("numero"),
        TestStructures.object("cliente", TestStructures.text("nome")),
        TestStructures.texts("etiquetas"));
    Declarations declarations = new Declarations(
        List.of(known.itemDefinitions().getFirst(), nested), List.of(),
        List.of(), List.of(), List.of(), known.messages(),
        List.of(property("a", "A", "pedido-inteiro",
            RetrievalExpression.of("pedido", "mensagem"))),
        List.of());

    List<ValidationIssue> issues = rules
        .of(graph(List.of(), List.of()).withDeclarations(declarations));

    assertEquals(List.of("nested-correlation-type:a"), keys(issues));
    assertEquals("A propriedade de correlação \"A\" precisa de uma estrutura "
        + "só com campos simples; não cabem na chave: \"cliente\", "
        + "\"etiquetas\".", issues.getFirst().message());
  }

  @Test
  void refusesRepeatedNamesOfPropertiesAndOfKeys() {
    RetrievalExpression number = RetrievalExpression.of("pedido",
        "mensagem.numero");

    List<ValidationIssue> issues = of(declaring(
        List.of(property("a", "Número", null, number),
            property("b", " Número ", null, number),
            property("c", null, null, number),
            property("d", null, null, number)),
        key("k1", "Pedido", "a"), key("k2", "Pedido", "b"),
        key("k3", " ", "c"), key("k4", " ", "d")));

    assertEquals(List.of("repeated-correlation-property-name:b",
        "repeated-correlation-key-name:k2"), keys(issues));
  }

  @Test
  void refusesAnUnknownOrRepeatedMessage() {
    List<ValidationIssue> issues = of(property("p", "Número", null,
        RetrievalExpression.of("nada", "mensagem.numero"),
        RetrievalExpression.of("pedido", "mensagem.numero"),
        RetrievalExpression.of("pedido", "mensagem.cliente")));

    assertEquals(List.of("unknown-message:p.nada",
        "repeated-retrieval-expression:p.pedido"), keys(issues));
  }

  @Test
  void refusesAnExpressionInAnotherLanguage() {
    List<ValidationIssue> issues = of(property("p", "Número", null,
        new RetrievalExpression(null, "pedido", "/numero",
            "http://www.w3.org/1999/XPath", List.of(), Map.of())));

    assertEquals(List.of("retrieval-expression-language:p.pedido"),
        keys(issues));
    assertEquals("A expressão que tira \"Número\" da mensagem "
        + "\"pedido.recebido\" está numa linguagem que a plataforma não "
        + "calcula; use CEL.", issues.getFirst().message());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "etapas.a.b | \"etapas\" não pode ser lido aqui; leia um campo da "
          + "mensagem como mensagem.<campo>",
      "mensagem | leia um campo da mensagem como mensagem.<campo>",
      "mensagem.sobra | a mensagem não tem o campo \"sobra\"",
      "mensagem.numero + | A expressão tem um erro de escrita perto da "
          + "posição 17"})
  void refusesAnExpressionThatDoesNotReadAFieldOfTheMessage(String path,
      String problem) {
    List<ValidationIssue> issues = ofPath("number", path);

    assertEquals(List.of("retrieval-expression:p.pedido"), keys(issues));
    assertEquals("A expressão que tira \"Número\" da mensagem "
        + "\"pedido.recebido\": " + problem + ".",
        issues.getFirst().message());
  }

  @Test
  void refusesABlankExpression() {
    assertEquals(List.of("retrieval-expression-blank:p.pedido"),
        keys(ofPath("number", " ")));
  }

  @Test
  void aMessageWithoutAStructureHasNoFieldToRead() {
    assertEquals(List.of("retrieval-expression:p.cancelado"),
        keys(of(property("p", null, null,
            RetrievalExpression.of("cancelado", "mensagem.numero")))));
  }

  @ParameterizedTest
  @CsvSource({"number,mensagem.numero", "text,mensagem.cliente",
      "date,mensagem.cliente", ",mensagem.numero",
      "boolean,mensagem.numero == mensagem.numero",
      "item-pedido,mensagem"})
  void acceptsAFieldThatServesTheTypeOfTheProperty(String type,
      String path) {
    assertEquals(List.of(), keys(ofPath(type, path)));
  }

  @ParameterizedTest
  @CsvSource({"number,mensagem.cliente", "text,mensagem.numero",
      "date,mensagem.numero", "boolean,mensagem.numero",
      "item-pedido,mensagem.numero"})
  void refusesAFieldOfAnotherType(String type, String path) {
    List<ValidationIssue> issues = ofPath(type, path);

    assertEquals(List.of("correlation-type-mismatch:p.pedido"),
        keys(issues));
    assertTrue(issues.getFirst().message()
        .endsWith(", que não é do tipo da propriedade."));
  }

  /** A propriedade que lê a mensagem do pedido com cliente e itens. */
  private List<ValidationIssue> ofStructuredMessage(String type,
      String path) {
    ItemDeclaration customer = TestStructures.item("cliente-item",
        TestStructures.text("nome"));
    ItemDeclaration order = TestStructures.item("item-inteiro",
        TestStructures.object("cliente", TestStructures.text("nome")),
        TestStructures.texts("etiquetas"));
    Declarations declarations = new Declarations(List.of(order, customer),
        List.of(), List.of(), List.of(), List.of(),
        List.of(MessageGraphs.message("pedido", MessageGraphs.ORDER,
            "item-inteiro")),
        List.of(property("p", "Número", type,
            RetrievalExpression.of("pedido", path))),
        List.of());
    return rules
        .of(graph(List.of(), List.of()).withDeclarations(declarations));
  }

  @ParameterizedTest
  @CsvSource({"text,mensagem.cliente.nome", "cliente-item,mensagem.cliente"})
  void readsInsideTheStructureOfTheMessage(String type, String path) {
    assertEquals(List.of(), keys(ofStructuredMessage(type, path)));
  }

  @ParameterizedTest
  @CsvSource({"number,mensagem.cliente.nome", "text,mensagem.cliente",
      "text,mensagem.etiquetas", "cliente-item,mensagem.etiquetas",
      "cliente-item,mensagem.cliente.nome"})
  void refusesTheInnerFieldOfAnotherType(String type, String path) {
    assertEquals(List.of("correlation-type-mismatch:p.pedido"),
        keys(ofStructuredMessage(type, path)));
  }

  @Test
  void tellsThePathThatTheMessageDoesNotHave() {
    List<ValidationIssue> issues = ofStructuredMessage("text",
        "mensagem.cliente.telefone");

    assertEquals("A expressão que tira \"Número\" da mensagem "
        + "\"pedido.recebido\": a mensagem não tem o campo "
        + "\"cliente.telefone\".", issues.getFirst().message());
  }

  @Test
  void refusesAKeyWithAnUnknownOrRepeatedProperty() {
    RetrievalExpression number = RetrievalExpression.of("pedido",
        "mensagem.numero");

    List<ValidationIssue> issues = of(
        declaring(List.of(property("p", null, null, number)),
            key("k", "Pedido", "p", "nada", "p")));

    assertEquals(List.of("unknown-correlation-property:k.nada",
        "repeated-correlation-property:k.p"), keys(issues));
  }

  @Test
  void aMessageCarriesAWholeKeyOrNone() {
    Declarations declarations = declaring(
        List.of(
            property("n", "Número", "number",
                RetrievalExpression.of("pedido", "mensagem.numero"),
                RetrievalExpression.of("pago", "mensagem.codigo")),
            property("l", "Loja", "text",
                RetrievalExpression.of("pago", "mensagem.loja"))),
        key("k", "Pedido e loja", "n", "l"));

    List<ValidationIssue> partial = of(declarations,
        sending("m", "pedido"), waiting("w", "pago"));

    assertEquals(List.of("incomplete-correlation-key:k.l.pedido"),
        keys(partial));
    assertEquals("A chave de correlação \"Pedido e loja\" está incompleta na "
        + "mensagem \"pedido.recebido\": falta a expressão da propriedade "
        + "\"Loja\".", partial.getFirst().message());
    assertEquals(List.of(), of(declarations, waiting("w", "pago")));
  }

  @Test
  void warnsAMessageThatCarriesNoKeyInAnyLevel() {
    Graph inner = sequence(waiting("w", "cancelado"));

    List<ValidationIssue> issues = of(CorrelationGraphs.orderOnly(),
        subprocess("sp", inner));

    ValidationIssue warning = issue(issues,
        "message-without-correlation-key:cancelado");
    assertEquals(1, issues.size());
    assertFalse(warning.isError());
    assertEquals("A mensagem \"pedido.cancelado\" não leva nenhuma chave de "
        + "correlação do processo; ela só é entregue quando uma única "
        + "execução a espera.", warning.message());
    assertEquals(List.of(), of(declaring(List.of()),
        waiting("w", "cancelado")));
  }

  @Test
  void theCanonicalFormOnlyChangesWhenThereIsCorrelation() {
    CorrelationKey named = key("k", "Pedido", "p");
    CorrelationProperty number = property("p", "Número", "number",
        new RetrievalExpression("x", "pedido", "mensagem.numero", "cel",
            List.of(), Map.of()),
        RetrievalExpression.of("pago", "mensagem.codigo"));
    Declarations with = new Declarations(List.of(), List.of(), List.of(),
        List.of(), List.of(), List.of(), List.of(number), List.of(named));

    assertEquals("{\"correlationKeys\":[{\"correlationPropertyRefs\":[\"p\"],"
        + "\"id\":\"k\",\"name\":\"Pedido\"}],\"correlationProperties\":[{"
        + "\"id\":\"p\",\"name\":\"Número\",\"retrievalExpressions\":[{"
        + "\"id\":\"x\",\"language\":\"urn:process-platform:expression:cel\","
        + "\"messagePath\":\"mensagem.numero\",\"messageRef\":\"pedido\"},{"
        + "\"messagePath\":\"mensagem.codigo\",\"messageRef\":\"pago\"}],"
        + "\"type\":\"number\"}],\"errors\":[],\"eventDefinitions\":[],"
        + "\"itemDefinitions\":[]}", CanonicalDeclarations.text(with));
    assertEquals(
        "{\"errors\":[],\"eventDefinitions\":[],\"itemDefinitions\":[]}",
        CanonicalDeclarations.text(new Declarations(List.of(), List.of(),
            List.of())));
  }
}
