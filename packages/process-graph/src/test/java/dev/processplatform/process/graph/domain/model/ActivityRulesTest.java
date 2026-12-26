package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestActivities.EMAIL_SEND;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.ActivityProblem.Code;
import dev.processplatform.process.graph.domain.port.out.ActivityTypes;

class ActivityRulesTest {

  @Test
  void aBlockWithTheActivityTheConnectionAndTheRequiredInputHasNoProblem() {
    Node message = block("m", NodeKind.SEND_MESSAGE, EMAIL_SEND, "c-mail",
        "to", "entrada.email", "subject", "\"Oi\"", "body", "\"Corpo\"");

    assertEquals(List.of(), problemsOf(request("r")));
    assertEquals(List.of(), problemsOf(message));
  }

  @Test
  void aBlockWithoutActivityOrConnectionIsRefused() {
    Node empty = node("r", NodeKind.AUTOMATED_TASK);

    List<ActivityProblem> problems = problemsOf(empty);

    assertEquals(List.of(Code.ACTIVITY_MISSING, Code.CONNECTION_MISSING),
        codesOf(problems));
    assertEquals(new ActivityProblem(Code.ACTIVITY_MISSING, "r", null,
        "r: escolha a atividade que o bloco executa."), problems.get(0));
    assertEquals("r: escolha a conexão que a atividade usa.",
        problems.get(1).message());
    assertEquals(NodeField.CONNECTION_ID, problems.get(1).code().field());
  }

  @Test
  void aSendTaskWithoutMessageOrActivityIsToldBothChoices() {
    ActivityProblem missing = problemsOf(node("m", NodeKind.SEND_MESSAGE))
        .get(0);

    assertEquals(new ActivityProblem(Code.ACTIVITY_MISSING, "m", null,
        "m: escolha a mensagem que o bloco envia ou a atividade que ele "
            + "executa."),
        missing);
    assertEquals(NodeField.ACTIVITY_TYPE, missing.code().field());
  }

  @Test
  void blankActivityAndConnectionCountAsMissing() {
    Node blank = node("r", NodeKind.AUTOMATED_TASK)
        .with(NodeField.ACTIVITY_TYPE, "  ")
        .with(NodeField.CONNECTION_ID, " ");

    assertEquals(List.of(Code.ACTIVITY_MISSING, Code.CONNECTION_MISSING),
        codesOf(problemsOf(blank)));
  }

  @Test
  void anActivityOutOfTheCatalogIsRefusedWithoutCheckingTheInput() {
    Node unknown = request("r").with(NodeField.ACTIVITY_TYPE,
        "http.request.v9");
    Node malformed = request("r").with(NodeField.ACTIVITY_TYPE, "http");

    List<ActivityProblem> problems = problemsOf(unknown);

    assertEquals(List.of(Code.ACTIVITY_UNKNOWN), codesOf(problems));
    assertEquals("r: a atividade \"http.request.v9\" não está no catálogo.",
        problems.get(0).message());
    assertEquals(List.of(Code.ACTIVITY_UNKNOWN),
        codesOf(problemsOf(malformed)));
  }

  @Test
  void aSendTaskWithADeclaredOperationTakesAnyActivityThatCallsTheService() {
    Node calling = block("m", NodeKind.SEND_MESSAGE, HTTP_REQUEST, "c-erp",
        "method", "\"POST\"", "path", "\"/pedidos\"")
        .with(NodeField.OPERATION_REF, OperationGraphs.LOOKUP);
    Node embedded = calling.with(NodeField.OPERATION_REF, "http.request.v1");
    Node missing = node("m", NodeKind.SEND_MESSAGE)
        .with(NodeField.OPERATION_REF, OperationGraphs.LOOKUP);

    assertEquals(List.of(), problemsOf(calling));
    assertEquals(List.of(Code.ACTIVITY_NOT_MESSAGE),
        codesOf(problemsOf(embedded)));
    assertEquals("m: escolha a atividade que chama a operação do serviço.",
        problemsOf(missing).get(0).message());
  }

  @Test
  void theMessageBlockOnlyTakesAMessageActivity() {
    Node message = block("m", NodeKind.SEND_MESSAGE, HTTP_REQUEST, "c-erp",
        "method", "\"GET\"", "path", "\"/\"");

    List<ActivityProblem> problems = problemsOf(message);

    assertEquals(List.of(Code.ACTIVITY_NOT_MESSAGE), codesOf(problems));
    assertEquals(NodeField.ACTIVITY_TYPE, problems.get(0).code().field());
  }

  @Test
  void theAutomatedTaskTakesAnyCategory() {
    Node automated = block("a", NodeKind.AUTOMATED_TASK, EMAIL_SEND,
        "c-mail", "to", "\"a@b.c\"", "subject", "\"s\"", "body", "\"b\"");

    assertEquals(List.of(), problemsOf(automated));
  }

  @Test
  void eachRequiredInputNeedsAnExpressionNamedByTheField() {
    Node missing = block("r", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "\"GET\"", "path", "   ", "body", "\"{}\"");

    List<ActivityProblem> problems = problemsOf(missing);

    assertEquals(List.of(new ActivityProblem(Code.ACTIVITY_INPUT_MISSING,
        "r", "path", "r: o campo \"Caminho\" da entrada da atividade é "
            + "obrigatório e precisa de uma expressão.")),
        problems);
    assertEquals(NodeField.INPUT_MAPPINGS, problems.get(0).code().field());
  }

  @Test
  void anExpressionForAFieldTheInputDoesNotHaveIsRefused() {
    Node extra = block("r", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "\"GET\"", "path", "\"/\"", "timeout", "30",
        "header", " ");

    assertEquals(List.of(new ActivityProblem(Code.ACTIVITY_INPUT_UNKNOWN,
        "r", "timeout",
        "r: a atividade não tem o campo \"timeout\" na entrada.")),
        problemsOf(extra));
  }

  @Test
  void twoExpressionsForTheSameFieldAreRefusedOnce() {
    Node twice = block("r", NodeKind.AUTOMATED_TASK, HTTP_REQUEST, "c-erp",
        "method", "\"GET\"", "path", "\"/a\"", "path", "\"/b\"", "path",
        "\"/c\"");

    assertEquals(List.of(new ActivityProblem(Code.ACTIVITY_INPUT_REPEATED,
        "r", "path", "r: o campo \"Caminho\" da entrada da atividade tem "
            + "mais de uma expressão.")),
        problemsOf(twice));
  }

  @Test
  void aFieldWithoutTitleIsNamedByItsName() {
    ActivityType untitled = new ActivityType(new ActivityRef("x", 1), "X",
        ActivityCategory.REQUEST, "http",
        List.of(ActivityField.of("code", "", ActivityField.Type.TEXT, true)),
        List.of());
    Node node = block("r", NodeKind.AUTOMATED_TASK, untitled, "c-erp");

    List<ActivityProblem> problems = ActivityRules.of(around(node),
        ActivityTypes.of(List.of(untitled)));

    assertEquals("r: o campo \"code\" da entrada da atividade é obrigatório"
        + " e precisa de uma expressão.", problems.get(0).message());
  }

  @Test
  void theInputOfTheGuidedActivityIsTheOneOfItsOperation() {
    Node wrong = ContractGraphs.reserving("r", "codigo", "\"P-1\"", "codigo",
        "\"P-2\"", "path", "\"/x\"");

    assertEquals(List.of(), guidedProblemsOf(ContractGraphs.reserving("r",
        "codigo", "\"P-1\"", "quantidade", "2")));
    assertEquals(
        List.of(
            new ActivityProblem(Code.ACTIVITY_INPUT_REPEATED, "r", "codigo",
                "r: o campo \"codigo\" da entrada da atividade tem mais de "
                    + "uma expressão."),
            new ActivityProblem(Code.ACTIVITY_INPUT_UNKNOWN, "r", "path",
                "r: a atividade não tem o campo \"path\" na entrada."),
            new ActivityProblem(Code.ACTIVITY_INPUT_MISSING, "r",
                "quantidade", "r: o campo \"quantidade\" da entrada da "
                    + "atividade é obrigatório e precisa de uma expressão.")),
        guidedProblemsOf(wrong));
  }

  @Test
  void theGuidedActivityWithoutAnOperationHasNoInputToCheck() {
    Node unchosen = block("r", NodeKind.AUTOMATED_TASK,
        ContractGraphs.HTTP_OPERATION, "", "path", "\"/x\"");

    assertEquals(List.of(Code.CONNECTION_MISSING),
        codesOf(guidedProblemsOf(unchosen)));
  }

  @Test
  void theGuidedActivityUsesTheConnectionOfTheBlock() {
    List<ConnectionUse> uses = ActivityRules.connectionUses(
        around(ContractGraphs.reserving("r")), ContractGraphs.catalog());

    assertEquals(List.of(new ConnectionUse(ContractGraphs.reserving("r"),
        ContractGraphs.CONNECTION, "http")), uses);
  }

  @Test
  void otherKindsAreNotActivityBlocks() {
    Node task = node("t", NodeKind.TASK).with(NodeField.ACTIVITY_TYPE, "x");

    assertEquals(List.of(), problemsOf(task));
  }

  @Test
  void listsTheConnectionUsesAlsoInsideTheDrawnSubprocesses() {
    Node inner = block("i", NodeKind.SEND_MESSAGE, EMAIL_SEND, "c-mail");
    Node subprocess = node("p", NodeKind.SUBPROCESS).with(NodeField.PROCESS,
        graph(List.of(inner), List.of()));
    Node unknown = request("u").with(NodeField.ACTIVITY_TYPE, "x.v1");
    Node withoutConnection = node("w", NodeKind.AUTOMATED_TASK)
        .with(NodeField.ACTIVITY_TYPE, "http.request.v1");
    Node task = node("t", NodeKind.TASK).with(NodeField.CONNECTION_ID, "c");
    Node emptySubprocess = node("q", NodeKind.SUBPROCESS);
    Graph drawing = graph(List.of(request("r"), subprocess, unknown,
        withoutConnection, task, emptySubprocess), List.of());

    List<ConnectionUse> uses = ActivityRules.connectionUses(drawing,
        TestActivities.catalog());

    assertEquals(List.of("r", "i"),
        uses.stream().map(ConnectionUse::nodeId).toList());
    assertEquals(new ConnectionUse(request("r"), "c-erp", "http"),
        uses.get(0));
    assertEquals("email", uses.get(1).connectionType());
  }

  @Test
  void theConnectionOfTheWorkspaceIsCheckedByWhoHasIt() {
    ConnectionUse use = new ConnectionUse(request("r"), "c-erp", "http");

    assertEquals(Optional.empty(), use.check("http"));
    assertEquals(new ActivityProblem(Code.CONNECTION_UNKNOWN, "r", null,
        "r: a conexão escolhida não existe neste espaço."),
        use.check(null).orElseThrow());
    ActivityProblem mismatch = use.check("email").orElseThrow();
    assertEquals(Code.CONNECTION_TYPE_MISMATCH, mismatch.code());
    assertEquals("connection-type-mismatch", mismatch.code().value());
    assertNull(mismatch.itemId());
  }

  private static List<ActivityProblem> problemsOf(Node node) {
    return ActivityRules.of(around(node), TestActivities.catalog());
  }

  private static List<ActivityProblem> guidedProblemsOf(Node node) {
    return ActivityRules.of(
        around(node).withDeclarations(ContractGraphs.declarations()),
        ContractGraphs.catalog());
  }

  private static List<Code> codesOf(List<ActivityProblem> problems) {
    List<Code> codes = new ArrayList<>();
    for (ActivityProblem problem : problems) {
      codes.add(problem.code());
    }
    return codes;
  }
}
