package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunDriver.complete;
import static dev.processplatform.process.graph.domain.model.RunGraphs.subprocess;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * A entrada da atividade calculada pelas expressões do bloco (ADR 0044), com
 * os dados que a etapa enxerga, na raiz e no canvas interno.
 */
class ActivityInputTest {

  /** O pedido, com o campo "caminho", e a requisição que o lê. */
  private static Graph requestAfterAsk(Node request) {
    Node ask = withFields(task("ask"),
        StepField.of("caminho", "Caminho", "text"));
    return graph(List.of(node("s", NodeKind.START), ask, request, end("e")),
        List.of(link("s", "ask"), link("ask", request.id()),
            link(request.id(), "e")));
  }

  @Test
  void computesTheInputWithTheStepsOfTheLevelByTheExactKey() {
    Node request = block("r", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "post", "path", "etapas.ask.caminho");
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("post", "POST");
    RunDriver run = RunDriver.started(requestAfterAsk(request), expressions);
    run.apply(complete("ask", Map.of("caminho", "/pedidos")));

    ActivityInput input = ActivityBlocks.inputOf(run.plan(), run.state(), "r",
        expressions);

    assertEquals(new ActivityInput(
        Map.of("method", "POST", "path", "/pedidos"), List.of()), input);
  }

  @Test
  void computesTheInputInsideAnInnerCanvasWithTheInputsOfTheSubprocess() {
    Node request = block("r", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "post", "path", "entrada.caminho", "body",
        "etapas.ask.caminho");
    Node inner = subprocess("sp", around(request)).with(
        NodeField.DATA_INPUTS,
        List.of(new DataMapping("i1", "caminho", "etapas.ask.caminho")));
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("post", "POST");
    RunDriver run = RunDriver.started(requestAfterAsk(inner), expressions);
    run.apply(complete("ask", Map.of("caminho", "/notas")));

    ActivityInput input = ActivityBlocks.inputOf(run.plan(), run.state(),
        "sp/r", expressions);

    assertEquals(Map.of("method", "POST", "path", "/notas"), input.values());
    assertEquals(List.of("body: O dado etapas.ask.caminho não existe."),
        input.problems());
  }

  @Test
  void anExpressionThatFailsBecomesAProblemNamedByTheField() {
    Node request = block("r", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "post", "path", "broken", "body", "list");
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("post", "POST").failing("broken", "Não calcula.")
        .returning("list", List.of("a"));
    RunDriver run = RunDriver.started(around(request), expressions);

    ActivityInput input = ActivityBlocks.inputOf(run.plan(), run.state(), "r",
        expressions);

    assertEquals(Map.of("method", "POST"), input.values());
    assertEquals(List.of("path: Não calcula.",
        "body: " + RunExpressions.NOT_A_VALUE), input.problems());
  }

  @Test
  void aBlankExpressionIsLeftOutOfTheInput() {
    Node request = block("r", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "post", "path", "slash", "body", "  ");
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("post", "POST").returning("slash", "/")
        .failing("  ", "Não deveria calcular.");
    RunDriver run = RunDriver.started(around(request), expressions);

    ActivityInput input = ActivityBlocks.inputOf(run.plan(), run.state(), "r",
        expressions);

    assertEquals(new ActivityInput(Map.of("method", "POST", "path", "/"),
        List.of()), input);
  }

  @Test
  void anAddressThatIsNotAnActivityBlockHasNoInput() {
    ScriptedExpressions expressions = new ScriptedExpressions();
    RunDriver run = RunDriver.started(around(task("t")), expressions);

    assertEquals(ActivityInput.EMPTY, ActivityBlocks.inputOf(run.plan(),
        run.state(), "t", expressions));
    assertEquals(ActivityInput.EMPTY, ActivityBlocks.inputOf(run.plan(),
        run.state(), "nowhere", expressions));
  }

  private static RunDriver reservingWith(ScriptedExpressions expressions) {
    Declarations declared = ContractGraphs.withReserveInput(
        ContractGraphs.declarations(), ContractGraphs.text("codigo", true),
        StructureGraphs.customer(), StructureGraphs.items());
    Node block = ContractGraphs.reserving("r", "codigo", "code", "cliente",
        "customer", "itens", "items");
    return RunDriver.started(
        RunLevel.of(around(block).withDeclarations(declared),
            PublishedGraphs.none(), Semantics.CURRENT,
            ContractGraphs.catalog()),
        expressions);
  }

  @Test
  void theOperationTakesTheObjectsAndTheListsOfTheExpressions() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("code", "P-1")
        .returning("customer", StructureGraphs.customerOf("Ana", "Recife"))
        .returning("items", List.of(StructureGraphs.itemOf("caixa-c", 3)));
    RunDriver run = reservingWith(expressions);

    ActivityInput input = ActivityBlocks.inputOf(run.plan(), run.state(), "r",
        expressions);

    assertEquals(new ActivityInput(Map.of("codigo", "P-1", "cliente",
        StructureGraphs.customerOf("Ana", "Recife"), "itens",
        List.of(StructureGraphs.itemOf("caixa-c", 3.0))), List.of()), input);
  }

  @Test
  void whatDoesNotFitTheStructureIsAProblemOfItsPath() {
    ScriptedExpressions expressions = new ScriptedExpressions()
        .returning("code", "P-1").returning("customer", "Ana")
        .returning("items", List.of(StructureGraphs.itemOf("caixa-c", "três"),
            StructureGraphs.itemOf("caixa-d", 1)));
    RunDriver run = reservingWith(expressions);

    ActivityInput input = ActivityBlocks.inputOf(run.plan(), run.state(), "r",
        expressions);

    assertEquals(List.of("cliente: " + RunExpressions.NOT_STRUCTURED,
        "itens[0].quantidade: o valor não é do tipo do campo."),
        input.problems());
  }
}
