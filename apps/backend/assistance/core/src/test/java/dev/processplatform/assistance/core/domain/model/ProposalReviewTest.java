package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.Assignee;
import dev.processplatform.process.graph.domain.model.Candidate;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;

/** O que a conferência aceita e cada motivo de recusa, por intenção. */
class ProposalReviewTest {

  private static final SuggestionSelection HIGH_BRANCH = new SuggestionSelection(
      Purchase.DECISION, Purchase.HIGH, "");
  private static final SuggestionSelection REASON_FIELD = new SuggestionSelection(
      Purchase.REQUEST, "", Purchase.REASON);
  private static final SuggestionSelection REQUEST_STEP = new SuggestionSelection(
      Purchase.REQUEST, "", "");
  private static final SuggestionSelection NOTHING = SuggestionSelection
      .nothing();

  @Test
  void acceptsAComparisonOnTheSelectedBranch() {
    ProposalVerdict verdict = editBranch(comparison("valor", ">=", "5000")
        .example(Purchase.REQUEST, "valor", "5000", Purchase.HIGH, false)
        .reference("step", Purchase.REQUEST, "")
        .reference("branch", Purchase.DECISION, Purchase.HIGH)
        .reference("field", Purchase.REQUEST, Purchase.AMOUNT).build());

    assertTrue(verdict.isAccepted());
    ProposedOperation operation = verdict.proposal().operations().getFirst();
    assertEquals(OperationType.SET_BRANCH_COMPARISON, operation.type());
    assertEquals("5000", operation.value());
    assertEquals(3, verdict.proposal().explanation().references().size());
    assertEquals(Purchase.HIGH,
        verdict.proposal().examples().getFirst().expectedBranchId());
  }

  @Test
  void acceptsARuleOnTheSelectedField() {
    ProposalVerdict verdict = editField(rule("urgente", "==", "true")
        .example("", "urgente", "true", "", true).build());

    assertTrue(verdict.isAccepted());
    assertTrue(verdict.proposal().operations().getFirst().required());
  }

  @Test
  void acceptsARuleThatOnlyChangesWhetherTheFieldIsRequired() {
    assertTrue(editField(rule("", "", "").build()).isAccepted());
  }

  @Test
  void acceptsOnlyQuestionsWhenSomethingIsMissing() {
    assertTrue(describe(NOTHING, new ProposalJson()
        .question("Qual valor pede a diretoria?", Purchase.DECISION)
        .question("Quem cadastra o pedido?", "").explained("")).isAccepted());
  }

  @Test
  void acceptsAWholeProcessDrawnFromNothing() {
    Map<String, Object> output = new ProposalJson()
        .operation("connect", "nodeId", "n2", "port", "out", "targetId", "n3")
        .operation("connect", "nodeId", "n1", "port", "out", "targetId", "n2")
        .operation("connect", "nodeId", "n3", "port", "b1", "targetId", "n4")
        .operation("connect", "nodeId", "n3", "port", "b2", "targetId", "n5")
        .operation("connect", "nodeId", "n4", "port", "approved", "targetId",
            "n5")
        .operation("connect", "nodeId", "n4", "port", "rejected", "targetId",
            "n5")
        .operation("setBranchComparison", "nodeId", "n3", "branchId", "b1",
            "dataNodeId", "n2", "dataKey", "valor", "operator", ">", "value",
            "1.000,50")
        .operation("setDefaultBranch", "nodeId", "n3", "branchId", "b2")
        .operation("setAssignee", "nodeId", "n4", "assignee", "a diretoria")
        .operation("addField", "id", "f1", "nodeId", "n2", "label", "Valor",
            "fieldType", "number", "key", "valor", "required", true)
        .operation("addField", "id", "f2", "nodeId", "n2", "label", "Tipo",
            "fieldType", "choice", "key", "tipo", "options",
            List.of("Serviço", "Produto"))
        .operation("setFieldRule", "nodeId", "n2", "fieldId", "f2",
            "dataKey", "valor", "operator", ">", "value", "10")
        .operation("addBranch", "id", "b1", "nodeId", "n3", "label", "Alto")
        .operation("addBranch", "id", "b2", "nodeId", "n3", "label", "Baixo")
        .operation("addStep", "id", "n1", "kind", "start", "label", "Início")
        .operation("addStep", "id", "n2", "kind", "human-task", "label",
            "Pedido", "source", "o comprador cadastra o pedido")
        .operation("addStep", "id", "n3", "kind", "decision", "label",
            "Valor alto?")
        .operation("addStep", "id", "n4", "kind", "approval", "label",
            "Diretoria")
        .operation("addStep", "id", "n5", "kind", "end", "label", "Fim")
        .build();

    ProposalVerdict verdict = review(SuggestionIntent.DESCRIBE_PROCESS,
        NOTHING, Graph.empty(), output);

    assertNull(verdict.refusal());
    List<ProposedOperation> operations = verdict.proposal().operations();
    assertEquals(OperationType.ADD_STEP, operations.getFirst().type());
    assertEquals(OperationType.SET_ASSIGNEE, operations.getLast().type());
    assertEquals("o comprador cadastra o pedido",
        operations.get(1).source());
  }

  @Test
  void refusesWhatDoesNotFitTheShape() {
    Map<String, Object> output = new ProposalJson().build();
    output.remove("examples");

    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, output));
  }

  @Test
  void refusesAProposalThatSaysNothing() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, new ProposalJson().explained(" ")));
  }

  @Test
  void refusesAnOperationThatTheIntentDoesNotTake() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        editBranch(new ProposalJson().operation("addStep", "id", "n1",
            "kind", "end", "label", "Fim").build()));
  }

  @Test
  void refusesABranchThatDoesNotExist() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        editBranch(new ProposalJson().operation("setBranchComparison",
            "nodeId", Purchase.DECISION, "branchId", "outro", "dataNodeId",
            Purchase.REQUEST, "dataKey", "valor", "operator", ">", "value",
            "1").build()));
  }

  @Test
  void refusesAFieldThatDoesNotExist() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        editField(new ProposalJson().operation("setFieldRule", "nodeId",
            Purchase.REQUEST, "fieldId", "outro").build()));
  }

  @Test
  void refusesAnInventedDataKey() {
    assertRefused(SuggestionFailure.UNKNOWN_DATA,
        editBranch(comparison("total_geral", ">", "1").build()));
  }

  @Test
  void refusesDataOfAStepThatComesAfterTheDecision() {
    assertRefused(SuggestionFailure.UNKNOWN_DATA,
        editBranch(new ProposalJson().operation("setBranchComparison",
            "nodeId", Purchase.DECISION, "branchId", Purchase.HIGH,
            "dataNodeId", Purchase.APPROVAL, "dataKey", "saida", "operator",
            "==", "value", "Aprovado").build()));
  }

  @Test
  void refusesARuleThatReadsTheFieldItself() {
    assertRefused(SuggestionFailure.UNKNOWN_DATA,
        editField(rule("justificativa", "filled", "").build()));
  }

  @Test
  void refusesARuleThatReadsAFieldOutsideTheForm() {
    assertRefused(SuggestionFailure.UNKNOWN_DATA,
        editField(rule("inexistente", "==", "true").build()));
  }

  @Test
  void refusesAnotherBranchThanTheSelectedOne() {
    assertRefused(SuggestionFailure.OUT_OF_SELECTION,
        editBranch(new ProposalJson().operation("setBranchComparison",
            "nodeId", Purchase.DECISION, "branchId", Purchase.NORMAL,
            "dataNodeId", Purchase.REQUEST, "dataKey", "valor", "operator",
            ">", "value", "1").build()));
  }

  @Test
  void refusesAnotherFieldThanTheSelectedOne() {
    assertRefused(SuggestionFailure.OUT_OF_SELECTION,
        editField(new ProposalJson().operation("setFieldRule", "nodeId",
            Purchase.REQUEST, "fieldId", Purchase.URGENT, "dataKey", "valor",
            "operator", ">", "value", "1").build()));
  }

  @Test
  void refusesToChangeAnExistingStepThatIsNotSelected() {
    assertRefused(SuggestionFailure.OUT_OF_SELECTION,
        describe(REQUEST_STEP, new ProposalJson().operation("setAssignee",
            "nodeId", Purchase.PAYMENT, "assignee", "financeiro").build()));
  }

  @Test
  void showsAnExistingStepBeforeAndAfterWhenNothingIsSelected() {
    ProposalVerdict verdict = describe(NOTHING,
        new ProposalJson()
            .operation("addBranch", "id", "b1", "nodeId", Purchase.DECISION,
                "label", "Urgente")
            .operation("setBranchComparison", "nodeId", Purchase.DECISION,
                "branchId", Purchase.HIGH, "dataNodeId", Purchase.REQUEST,
                "dataKey", "valor", "operator", ">", "value", "5000")
            .build());

    assertNull(verdict.refusal());
    assertEquals(1, verdict.proposal().changedSteps().size());
    StepChange change = verdict.proposal().changedSteps().getFirst();
    assertEquals(Purchase.DECISION, change.nodeId());
    assertEquals(2, items(change.before(), "branches").size());
    assertEquals(3, items(change.after(), "branches").size());
    assertEquals("etapas.pedido.valor > 1000",
        items(change.before(), "branches").getFirst().get("condition"));
    assertNull(
        items(change.after(), "branches").getFirst().get("condition"));
    assertEquals(
        Map.of("dataNodeId", Purchase.REQUEST, "dataKey", "valor",
            "operator", ">", "value", "5000"),
        items(change.after(), "branches").getFirst().get("comparison"));
  }

  @Test
  void showsANewFieldAndItsRuleInAnExistingStep() {
    ProposalVerdict verdict = describe(NOTHING,
        new ProposalJson()
            .operation("addField", "id", "f1", "nodeId", Purchase.REQUEST,
                "label", "Prazo", "fieldType", "number", "key", "prazo")
            .operation("setFieldRule", "nodeId", Purchase.REQUEST, "fieldId",
                "f1", "required", true, "dataKey", "urgente", "operator",
                "==", "value", "true")
            .build());

    assertNull(verdict.refusal());
    StepChange change = verdict.proposal().changedSteps().getFirst();
    assertEquals(3, items(change.before(), "fields").size());
    Map<?, ?> added = items(change.after(), "fields").getLast();
    assertEquals(true, added.get("required"));
    assertEquals("urgente",
        ((Map<?, ?>) added.get("comparison")).get("dataKey"));
  }

  @Test
  void showsANewFieldThatOnlyBecomesRequired() {
    ProposalVerdict verdict = describe(NOTHING,
        new ProposalJson()
            .operation("addField", "id", "f1", "nodeId", Purchase.REQUEST,
                "label", "Prazo", "fieldType", "number", "key", "prazo")
            .operation("setFieldRule", "nodeId", Purchase.REQUEST, "fieldId",
                "f1", "required", true)
            .build());

    Map<?, ?> added = items(
        verdict.proposal().changedSteps().getFirst().after(), "fields")
        .getLast();
    assertEquals(true, added.get("required"));
    assertNull(added.get("comparison"));
  }

  @Test
  void reportsNoChangedStepWhenTheProposalOnlyCreates() {
    ProposalVerdict verdict = describe(NOTHING,
        newStep("n1", "human-task").operation("setAssignee", "nodeId", "n1",
            "assignee", "financeiro").build());

    assertEquals(List.of(), verdict.proposal().changedSteps());
  }

  @Test
  void reportsNoChangedStepWithASelection() {
    ProposalVerdict verdict = describe(REQUEST_STEP,
        new ProposalJson().operation("addField", "id", "f1", "nodeId",
            Purchase.REQUEST, "label", "Prazo", "fieldType", "number", "key",
            "prazo").build());

    assertNull(verdict.refusal());
    assertEquals(List.of(), verdict.proposal().changedSteps());
  }

  @Test
  void showsTheRuleThatAnExistingFieldHadAndTheOneItGets() {
    ProposalVerdict verdict = describe(NOTHING,
        rule("valor", ">", "10").build());

    assertNull(verdict.refusal());
    StepChange change = verdict.proposal().changedSteps().getFirst();
    Map<?, ?> before = items(change.before(), "fields").getLast();
    Map<?, ?> after = items(change.after(), "fields").getLast();
    assertEquals("formulario.urgente == true", before.get("visibleWhen"));
    assertNull(after.get("visibleWhen"));
    assertEquals("valor",
        ((Map<?, ?>) after.get("comparison")).get("dataKey"));
  }

  @Test
  void keepsTheRuleWhenOnlyTheObligationChanges() {
    ProposalVerdict verdict = describe(NOTHING, rule("", "", "").build());

    StepChange change = verdict.proposal().changedSteps().getFirst();
    assertEquals("formulario.urgente == true",
        items(change.after(), "fields").getLast().get("visibleWhen"));
  }

  @ParameterizedTest
  @CsvSource({"person, p-7", "card-assignee, "})
  void showsTheAssigneeBeforeAndTheOneProposed(String kind, String id) {
    Graph design = Graph.of(Purchase.graph().nodes().stream()
        .map(node -> node.id().equals(Purchase.PAYMENT)
            ? node.with(NodeField.ASSIGNEE, new Assignee(kind, id))
            : node)
        .toList(), Purchase.graph().edges());

    ProposalVerdict verdict = review(SuggestionIntent.DESCRIBE_PROCESS,
        NOTHING, design, new ProposalJson().operation("setAssignee",
            "nodeId", Purchase.PAYMENT, "assignee", "financeiro").build());

    assertNull(verdict.refusal());
    StepChange change = verdict.proposal().changedSteps().getFirst();
    Map<?, ?> before = (Map<?, ?>) change.before().get("assignee");
    assertEquals(kind, before.get("kind"));
    assertEquals(id, before.get("id"));
    assertNull(change.after().get("assignee"));
    assertEquals("financeiro", change.after().get("assigneeText"));
    assertEquals(verdict.proposal(),
        Proposal.ofValues(verdict.proposal().toValues()));
  }

  @Test
  void showsTheCandidatesBeforeAndDropsThemWithAnAssignee() {
    Graph design = paymentWith(List.of(new Candidate("person", "p-7"),
        new Candidate("position", "c-1", null, "execucao.iniciadaPor"),
        new Candidate("person", null, "etapas.pedido.valor", null)));

    ProposalVerdict verdict = review(SuggestionIntent.DESCRIBE_PROCESS,
        NOTHING, design, new ProposalJson().operation("setAssignee",
            "nodeId", Purchase.PAYMENT, "assignee", "financeiro").build());

    assertNull(verdict.refusal());
    StepChange change = verdict.proposal().changedSteps().getFirst();
    assertEquals(
        List.of(Map.of("kind", "person", "id", "p-7"),
            Map.of("kind", "position", "id", "c-1", "sameUnitAs",
                "execucao.iniciadaPor"),
            Map.of("kind", "person", "expression", "etapas.pedido.valor")),
        change.before().get("candidates"));
    assertFalse(change.after().containsKey("candidates"));
    assertEquals("financeiro", change.after().get("assigneeText"));
    assertEquals(verdict.proposal(),
        Proposal.ofValues(verdict.proposal().toValues()));
  }

  @Test
  void tellsAnEmptyListOfCandidatesFromNone() {
    Map<String, Object> output = new ProposalJson().operation("setAssignee",
        "nodeId", Purchase.PAYMENT, "assignee", "financeiro").build();

    StepChange nobody = review(SuggestionIntent.DESCRIBE_PROCESS, NOTHING,
        paymentWith(List.of()), output).proposal().changedSteps().getFirst();
    StepChange anyone = review(SuggestionIntent.DESCRIBE_PROCESS, NOTHING,
        Purchase.graph(), output).proposal().changedSteps().getFirst();

    assertEquals(List.of(), nobody.before().get("candidates"));
    assertFalse(anyone.before().containsKey("candidates"));
  }

  private static Graph paymentWith(List<Candidate> candidates) {
    return Graph.of(Purchase.graph().nodes().stream()
        .map(node -> node.id().equals(Purchase.PAYMENT)
            ? node.with(NodeField.CANDIDATES, candidates)
            : node)
        .toList(), Purchase.graph().edges());
  }

  @Test
  void refusesAReviewThatTheModelWroteByItself() {
    Map<String, Object> output = newStep("n1", "human-task").build();
    output.put("bypassedApprovals", List.of());

    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, output));
  }

  @Test
  void refusesALinkBetweenTwoStepsOutsideTheSelection() {
    Graph design = without(Purchase.graph(), Purchase.APPROVAL + "-rejected");

    assertRefused(SuggestionFailure.OUT_OF_SELECTION,
        review(SuggestionIntent.DESCRIBE_PROCESS, REQUEST_STEP, design,
            new ProposalJson().operation("connect", "nodeId",
                Purchase.APPROVAL, "port", "rejected", "targetId",
                Purchase.REFUSED).build()));
  }

  @Test
  void linksTheSelectedStepToAnExistingOne() {
    Graph design = without(Purchase.graph(), Purchase.APPROVAL + "-rejected");
    SuggestionSelection approval = new SuggestionSelection(Purchase.APPROVAL,
        "", "");

    assertTrue(review(SuggestionIntent.DESCRIBE_PROCESS, approval, design,
        new ProposalJson().operation("connect", "nodeId", Purchase.APPROVAL,
            "port", "rejected", "targetId", Purchase.REFUSED).build())
        .isAccepted());
  }

  @Test
  void warnsAboutAPathAroundAnApproval() {
    Map<String, Object> output = new ProposalJson()
        .operation("insertStep", "id", "n1", "kind", "decision", "label",
            "Urgente?", "edgeId", Purchase.REQUEST + "-out", "port", "b1")
        .operation("addBranch", "id", "b1", "nodeId", "n1", "label", "Não")
        .operation("addBranch", "id", "b2", "nodeId", "n1", "label", "Sim")
        .operation("connect", "nodeId", "n1", "port", "b2", "targetId",
            Purchase.MERGE)
        .build();

    ProposalVerdict verdict = review(SuggestionIntent.DESCRIBE_PROCESS,
        NOTHING, Purchase.approvedAlways(), output);

    assertNull(verdict.refusal());
    assertEquals(List.of(Purchase.APPROVAL),
        verdict.proposal().bypassedApprovals());
    assertEquals(verdict.proposal(),
        Proposal.ofValues(verdict.proposal().toValues()));
  }

  @Test
  void insertsAStepInALinkWithoutTouchingTheApproval() {
    Map<String, Object> output = new ProposalJson()
        .operation("insertStep", "id", "n1", "kind", "human-task", "label",
            "Conferência", "edgeId", Purchase.REQUEST + "-out", "port", "out")
        .build();

    assertTrue(review(SuggestionIntent.DESCRIBE_PROCESS, REQUEST_STEP,
        Purchase.approvedAlways(), output).isAccepted());
  }

  @Test
  void refusesToInsertAStepFarFromTheSelection() {
    assertRefused(SuggestionFailure.OUT_OF_SELECTION,
        describe(REQUEST_STEP, new ProposalJson().operation("insertStep",
            "id", "n1", "kind", "human-task", "label", "Conferência",
            "edgeId", Purchase.PAYMENT + "-out", "port", "out").build()));
  }

  @Test
  void refusesALinkThatDoesNotExist() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        describe(NOTHING, new ProposalJson().operation("insertStep", "id",
            "n1", "kind", "human-task", "label", "Conferência", "edgeId",
            "outra", "port", "out").build()));
  }

  @Test
  void refusesALinkToAStepThatDoesNotExist() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        describe(NOTHING, newStep("n1", "human-task").operation("connect",
            "nodeId", "n1", "port", "out", "targetId", "n9").build()));
  }

  @Test
  void refusesAnOutputThatTheStepDoesNotHave() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        describe(NOTHING, newStep("n1", "human-task").operation("connect",
            "nodeId", "n1", "port", "approved", "targetId", Purchase.END)
            .build()));
  }

  @Test
  void refusesAnOutputThatIsAlreadyTaken() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, newStep("n1", "end").operation("connect", "nodeId",
            Purchase.REQUEST, "port", "out", "targetId", "n1").build()));
  }

  @ParameterizedTest
  @ValueSource(strings = {Purchase.START, Purchase.DECISION,
      Purchase.PAYMENT})
  void refusesALinkIntoAStepThatTakesNoMore(String target) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, newStep("n1", "human-task").operation("connect",
            "nodeId", "n1", "port", "out", "targetId", target).build()));
  }

  @ParameterizedTest
  @CsvSource({"n1, '', Conferência", "n1, human-task, ' '",
      "'', human-task, Conferência", "pedido, human-task, Conferência"})
  void refusesAStepWithoutKindNameOrNewId(String id, String kind,
      String label) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, new ProposalJson().operation("addStep", "id", id,
            "kind", kind, "label", label).build()));
  }

  @Test
  void refusesABranchOutsideADecision() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, newStep("n1", "human-task").operation("addBranch",
            "id", "b1", "nodeId", "n1", "label", "Sim").build()));
  }

  @ParameterizedTest
  @CsvSource({"decision, number, prazo", "human-task, '', prazo",
      "human-task, choice, prazo", "human-task, number, Prazo Final",
      "human-task, number, saida"})
  void refusesAFieldThatTheFormWouldNotTake(String kind, String type,
      String key) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, newStep("n1", kind).operation("addField", "id",
            "f1", "nodeId", "n1", "label", "Prazo", "fieldType", type, "key",
            key).build()));
  }

  @Test
  void refusesOptionsOutsideAChoice() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, newStep("n1", "human-task").operation("addField",
            "id", "f1", "nodeId", "n1", "label", "Prazo", "fieldType",
            "number", "key", "prazo", "options", List.of("Um")).build()));
  }

  @Test
  void refusesAFieldKeyThatTheFormAlreadyHas() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(REQUEST_STEP, new ProposalJson().operation("addField", "id",
            "f1", "nodeId", Purchase.REQUEST, "label", "Valor", "fieldType",
            "number", "key", "valor").build()));
  }

  @ParameterizedTest
  @CsvSource({"decision, a diretoria", "human-task, ' '"})
  void refusesAnAssigneeThatTheStepWouldNotTake(String kind,
      String assignee) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, newStep("n1", kind).operation("setAssignee",
            "nodeId", "n1", "assignee", assignee).build()));
  }

  @Test
  void refusesAQuestionWithoutText() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, new ProposalJson().question(" ", "").build()));
  }

  @Test
  void refusesAQuestionAboutAStepThatDoesNotExist() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE, describe(NOTHING,
        new ProposalJson().question("Quem aprova?", "outro").build()));
  }

  @ParameterizedTest
  @CsvSource({"step, outro, ''", "branch, decisao, outro",
      "field, pedido, outro"})
  void refusesAReferenceThatDoesNotExist(String kind, String nodeId,
      String itemId) {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        describe(NOTHING, new ProposalJson().reference(kind, nodeId, itemId)
            .build()));
  }

  @Test
  void refusesAnExampleForABranchThatDoesNotExist() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        editBranch(comparison("valor", ">", "1")
            .example(Purchase.REQUEST, "valor", "2", "outro", false)
            .build()));
  }

  @Test
  void refusesAnExampleWithAnInventedDataKey() {
    assertRefused(SuggestionFailure.UNKNOWN_DATA,
        editBranch(comparison("valor", ">", "1")
            .example(Purchase.REQUEST, "total", "2", Purchase.HIGH, false)
            .build()));
  }

  @Test
  void refusesAnExampleWithAValueOfAnotherType() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        editBranch(comparison("valor", ">", "1")
            .example(Purchase.REQUEST, "valor", "muito", Purchase.HIGH, false)
            .build()));
  }

  @Test
  void refusesAnExampleWithoutValues() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT, editBranch(
        comparison("valor", ">", "1").exampleWithoutValues().build()));
  }

  @Test
  void refusesAnExampleInAWholeProcess() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(NOTHING, new ProposalJson().example(Purchase.REQUEST,
            "valor", "2", Purchase.HIGH, false).build()));
  }

  @ParameterizedTest
  @CsvSource({"campo-valor, 10", "campo-valor, ''", "'', 10"})
  void refusesAFieldSuggestionThatNobodyAskedFor(String fieldId,
      String value) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT, describe(NOTHING,
        new ProposalJson().fieldSuggestion(fieldId, value).build()));
  }

  private static List<Map<?, ?>> items(Map<String, Object> step,
      String name) {
    return ((List<?>) step.get(name)).stream()
        .<Map<?, ?>>map(item -> (Map<?, ?>) item).toList();
  }

  private static ProposalJson comparison(String dataKey, String operator,
      String value) {
    return new ProposalJson().operation("setBranchComparison", "nodeId",
        Purchase.DECISION, "branchId", Purchase.HIGH, "dataNodeId",
        Purchase.REQUEST, "dataKey", dataKey, "operator", operator, "value",
        value);
  }

  private static ProposalJson rule(String dataKey, String operator,
      String value) {
    return new ProposalJson().operation("setFieldRule", "nodeId",
        Purchase.REQUEST, "fieldId", Purchase.REASON, "required", true,
        "dataKey", dataKey, "operator", operator, "value", value);
  }

  private static ProposalJson newStep(String id, String kind) {
    return new ProposalJson().operation("addStep", "id", id, "kind", kind,
        "label", "Etapa nova");
  }

  private static ProposalVerdict editBranch(Map<String, Object> output) {
    return review(SuggestionIntent.EDIT_BRANCH, HIGH_BRANCH, Purchase.graph(),
        output);
  }

  private static ProposalVerdict editField(Map<String, Object> output) {
    return review(SuggestionIntent.EDIT_FIELD, REASON_FIELD, Purchase.graph(),
        output);
  }

  private static ProposalVerdict describe(SuggestionSelection selection,
      Map<String, Object> output) {
    return review(SuggestionIntent.DESCRIBE_PROCESS, selection,
        Purchase.graph(), output);
  }

  private static ProposalVerdict review(SuggestionIntent intent,
      SuggestionSelection selection, Graph level,
      Map<String, Object> output) {
    Graph shared = SharedDesign.of(intent, selection, level);
    return new ProposalReview(intent, selection, shared).of(output);
  }

  private static Graph without(Graph graph, String edgeId) {
    return Graph.of(graph.nodes(), graph.edges().stream()
        .filter(edge -> !edge.id().equals(edgeId)).toList());
  }

  private static void assertRefused(SuggestionFailure expected,
      ProposalVerdict verdict) {
    assertEquals(expected, verdict.refusal());
    assertNull(verdict.proposal());
  }
}
