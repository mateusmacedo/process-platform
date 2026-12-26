package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.key;
import static dev.processplatform.process.graph.domain.model.CorrelationGraphs.property;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.KEY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.NUMBER_PATH;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.PROPERTY_ID;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.asking;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.binding;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscribing;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.subscription;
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
import dev.processplatform.process.graph.domain.model.CorrelationPropertyBinding;
import dev.processplatform.process.graph.domain.model.CorrelationSubscription;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.RetrievalExpression;
import dev.processplatform.process.graph.domain.model.TestActivities;

class CorrelationSubscriptionRulesTest {

  private static final String STORE_ID = "prop-loja";

  private final CorrelationRules rules = new CorrelationRules(
      new FakeExpressions());

  /** As assinaturas num processo com a etapa "t" e as duas chaves. */
  private List<ValidationIssue> of(CorrelationSubscription... declared) {
    return rules.of(sequence(asking()).withDeclarations(
        subscribing(CorrelationGraphs.declarations(), declared)));
  }

  private List<ValidationIssue> ofPath(String dataPath) {
    return of(subscription("s", KEY_ID, binding(PROPERTY_ID, dataPath)));
  }

  @Test
  void acceptsAProcessThatBindsTheWholeKeyToItsData() {
    Graph drawn = sequence(asking(), receiving("r", "pago"));

    assertEquals(List.of(),
        new GraphValidator(new FakeExpressions()).validate(drawn));
  }

  @Test
  void thePublicationSeesTheProblemsOfTheSubscriptions() {
    Graph drawn = sequence(asking(), receiving("r", "pago"))
        .withDeclarations(subscribing(CorrelationGraphs.orderOnly(),
            subscription("s", KEY_ID)));

    List<ValidationIssue> issues = new GraphValidator(new FakeExpressions())
        .validate(drawn);

    assertEquals(List.of("missing-correlation-binding:s." + PROPERTY_ID),
        keys(issues));
    assertTrue(issues.getFirst().isError());
    assertEquals("A assinatura da chave de correlação \"Pedido\" precisa de "
        + "um vínculo para a propriedade \"Número do pedido\".",
        issues.getFirst().message());
  }

  @Test
  void refusesAnUnknownKeyAndASecondSubscriptionOfTheSameKey() {
    CorrelationPropertyBinding number = binding(PROPERTY_ID, NUMBER_PATH);

    List<ValidationIssue> issues = of(subscription("s1", "nada"),
        subscription("s2", KEY_ID, number),
        subscription("s3", KEY_ID, number));

    assertEquals(List.of("unknown-correlation-key:s1",
        "repeated-correlation-subscription:s3"), keys(issues));
    assertEquals("Uma assinatura de correlação refere uma chave que não "
        + "existe.", issues.getFirst().message());
    assertEquals("A chave de correlação \"Pedido\" tem mais de uma "
        + "assinatura.", issues.getLast().message());
  }

  @Test
  void refusesABindingThatIsUnknownRepeatedOrOutsideTheKey() {
    List<ValidationIssue> issues = of(subscription("s", KEY_ID,
        binding(PROPERTY_ID, NUMBER_PATH), binding("nada", NUMBER_PATH),
        binding(PROPERTY_ID, NUMBER_PATH), binding(STORE_ID, NUMBER_PATH)));

    assertEquals(List.of("unknown-correlation-property:s.nada",
        "repeated-correlation-binding:s." + PROPERTY_ID,
        "correlation-binding-outside-key:s." + STORE_ID), keys(issues));
    assertEquals("A assinatura da chave de correlação \"Pedido\" refere uma "
        + "propriedade que não existe.", issues.getFirst().message());
    assertEquals("A assinatura da chave de correlação \"Pedido\" tem mais de "
        + "um vínculo para a propriedade \"Número do pedido\".",
        issues.get(1).message());
    assertEquals("A assinatura da chave de correlação \"Pedido\" tem um "
        + "vínculo para \"Código da loja\", que não é uma propriedade dela.",
        issues.getLast().message());
  }

  @Test
  void aPropertyThatDoesNotExistIsAProblemOfTheKeyOnly() {
    Declarations declared = CorrelationGraphs.declaring(
        List.of(property("p", "Número", "number",
            RetrievalExpression.of("pedido", "mensagem.numero"))),
        key("k", "Pedido", "p", "nada"));

    List<ValidationIssue> issues = rules
        .of(sequence(asking()).withDeclarations(subscribing(declared,
            subscription("s", "k", binding("p", NUMBER_PATH)))));

    assertEquals(List.of("unknown-correlation-property:k.nada"),
        keys(issues));
  }

  @Test
  void aKeyWithoutPropertyCannotHaveASubscription() {
    Declarations declared = CorrelationGraphs.declaring(List.of(),
        key("k", "Vazia"), key("livre", "Livre"));

    List<ValidationIssue> issues = rules
        .of(sequence(asking()).withDeclarations(
            subscribing(declared, subscription("s", "k"))));

    assertEquals(List.of("correlation-key-without-property:k"),
        keys(issues));
    assertEquals("A chave de correlação \"Vazia\" é usada por uma assinatura "
        + "e precisa de ao menos uma propriedade.",
        issues.getFirst().message());
  }

  @Test
  void refusesAnExpressionInAnotherLanguageOrBlank() {
    CorrelationPropertyBinding xpath = new CorrelationPropertyBinding(null,
        PROPERTY_ID, "/numero", "http://www.w3.org/1999/XPath", List.of(),
        Map.of());

    List<ValidationIssue> issues = of(subscription("s", KEY_ID, xpath),
        subscription("l", "key-loja", binding(STORE_ID, " ")));

    assertEquals(List.of("correlation-binding-language:s." + PROPERTY_ID,
        "correlation-binding-blank:l." + STORE_ID), keys(issues));
    assertEquals("O vínculo da propriedade \"Número do pedido\" na "
        + "assinatura da chave \"Pedido\" está numa linguagem que a "
        + "plataforma não calcula; use CEL.", issues.getFirst().message());
    assertEquals("O vínculo da propriedade \"Código da loja\" na assinatura "
        + "da chave \"Loja\" está sem expressão.",
        issues.getLast().message());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "etapas.nada.numero | não existe bloco com a chave \"nada\"",
      "etapas.t.sobra | o bloco t não tem o dado \"sobra\"",
      "etapas.t | leia um dado como etapas.<bloco>.<dado>",
      "mensagem.numero | \"mensagem\" não é um dado conhecido; use "
          + "etapas.<bloco>.<dado>",
      "entrada | leia uma entrada como entrada.<dado>",
      "etapas.t.numero + | A expressão tem um erro de escrita perto da "
          + "posição 17"})
  void refusesAnExpressionThatDoesNotReadTheDataOfTheProcess(String path,
      String problem) {
    List<ValidationIssue> issues = ofPath(path);

    assertEquals(List.of("correlation-binding-expression:s." + PROPERTY_ID),
        keys(issues));
    assertEquals("O vínculo da propriedade \"Número do pedido\" na "
        + "assinatura da chave \"Pedido\": " + problem + ".",
        issues.getFirst().message());
  }

  @Test
  void warnsThatTheInputOfTheCallMayNotCome() {
    List<ValidationIssue> issues = ofPath("entrada.numero");

    assertEquals(List.of("correlation-binding-expression:s." + PROPERTY_ID),
        keys(issues));
    assertFalse(issues.getFirst().isError());
  }

  @ParameterizedTest
  @CsvSource({"etapas.t,", "etapas.t.numero,",
      "etapas.nada,correlation-binding-expression:s.p",
      "entrada.t,correlation-binding-expression:s.p"})
  void aStructureMayReadAWholeStep(String path, String problem) {
    Declarations declared = CorrelationGraphs.declaring(
        List.of(property("p", "Pedido", "item-pedido",
            RetrievalExpression.of("pedido", "mensagem"))),
        key("k", "Pedido", "p"));

    List<ValidationIssue> issues = rules
        .of(sequence(asking()).withDeclarations(subscribing(declared,
            subscription("s", "k", binding("p", path)))));

    assertEquals(problem == null ? List.of() : List.of(problem),
        keys(issues));
  }

  @Test
  void readsTheResultOfAnActivityOfTheCatalog() {
    CorrelationRules withCatalog = new CorrelationRules(
        new FakeExpressions(), TestActivities.catalog());
    Graph drawn = graph(List.of(TestActivities.request("a")), List.of())
        .withDeclarations(subscribing(CorrelationGraphs.declarations(),
            subscription("l", "key-loja",
                binding(STORE_ID, "etapas.a.body"))));

    assertEquals(List.of(), withCatalog.of(drawn));
    assertEquals(
        List.of("correlation-binding-expression:l." + STORE_ID),
        keys(rules.of(drawn)));
  }

  @Test
  void twoDefinitionsCannotShareTheIdOfASubscription() {
    Graph drawn = sequence(asking()).withDeclarations(
        subscribing(CorrelationGraphs.orderOnly(), subscription(KEY_ID,
            KEY_ID, binding(PROPERTY_ID, NUMBER_PATH))));

    assertEquals(List.of("duplicate-declaration-id:" + KEY_ID),
        keys(DeclarationRules.of(drawn)));
  }
}
