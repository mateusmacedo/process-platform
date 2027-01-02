package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

class ChangeProcessReviewTest {

  private static final String LINK_TO_PAYMENT = "reune-out";
  private static final String LINK_FROM_REQUEST = "pedido-out";
  private static final String LINK_FROM_PAYMENT = "pagamento-out";

  @Test
  void renamesAStepAndShowsItsNameBeforeAndAfter() {
    ProposalVerdict verdict = change(new ProposalJson().operation(
        "renameStep", "nodeId", Purchase.PAYMENT, "label", "Pagar"));

    assertAccepted(verdict);
    StepChange changed = verdict.proposal().changedSteps().get(0);
    assertEquals("Pagamento", changed.before().get("label"));
    assertEquals("Pagar", changed.after().get("label"));
  }

  @Test
  void refusesANameInBlank() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        change(new ProposalJson().operation("renameStep", "nodeId",
            Purchase.PAYMENT, "label", " ")));
  }

  @Test
  void takesALinkToAnotherStep() {
    assertAccepted(change(new ProposalJson().operation("reconnect", "edgeId",
        LINK_TO_PAYMENT, "targetId", Purchase.END)));
  }

  @Test
  void refusesToTakeALinkToWhereItAlreadyGoes() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        change(new ProposalJson().operation("reconnect", "edgeId",
            LINK_TO_PAYMENT, "targetId", Purchase.PAYMENT)));
  }

  @Test
  void refusesToTakeALinkToAStepThatTakesNoInput() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        change(new ProposalJson().operation("reconnect", "edgeId",
            LINK_TO_PAYMENT, "targetId", Purchase.START)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"reconnect", "disconnect"})
  void refusesALinkThatDoesNotExist(String operation) {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        change(new ProposalJson().operation(operation, "edgeId", "nenhuma",
            "targetId", Purchase.END)));
  }

  @Test
  void refusesToTakeALinkToAStepThatDoesNotExist() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        change(new ProposalJson().operation("reconnect", "edgeId",
            LINK_TO_PAYMENT, "targetId", "nenhum")));
  }

  @Test
  void removesAStepAfterTakingTheLinkAroundIt() {
    assertAccepted(change(new ProposalJson()
        .operation("reconnect", "edgeId", LINK_TO_PAYMENT, "targetId",
            Purchase.END)
        .operation("removeStep", "nodeId", Purchase.PAYMENT)));
  }

  @Test
  void removesAStepBetweenTwoThatTakeOnlyOneInput() {
    Graph design = Graph.of(
        List.of(Node.of("i", NodeKind.START, "Início"),
            Node.of("a", NodeKind.HUMAN_TASK, "Conferir"),
            Node.of("b", NodeKind.HUMAN_TASK, "Registrar")),
        List.of(Purchase.link("i", "out", "a"),
            Purchase.link("a", "out", "b")));

    assertAccepted(change(design, new ProposalJson()
        .operation("removeStep", "nodeId", "a")
        .operation("reconnect", "edgeId", "i-out", "targetId", "b")));
  }

  @Test
  void refusesASecondInputInAStepThatTakesOnlyOne() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        change(new ProposalJson().operation("reconnect", "edgeId",
            "decisao-normal", "targetId", Purchase.PAYMENT)));
  }

  @Test
  void changesTheStepThatAlreadyTookTwoInputsBeforeTheRequest() {
    List<Edge> links = new ArrayList<>(Purchase.graph().edges());
    links.add(Edge.of("repetida", Purchase.DECISION, "outra",
        Purchase.PAYMENT));

    assertAccepted(change(Graph.of(Purchase.graph().nodes(), links),
        new ProposalJson().operation("renameStep", "nodeId",
            Purchase.PAYMENT, "label", "Pagar")));
  }

  @Test
  void removesALinkAndConnectsItsSourceToAnotherStep() {
    assertAccepted(change(new ProposalJson()
        .operation("disconnect", "edgeId", LINK_FROM_PAYMENT)
        .operation("connect", "nodeId", Purchase.PAYMENT, "port", "out",
            "targetId", Purchase.REFUSED)));
  }

  @Test
  void removesTheEventsAttachedToTheStep() {
    Graph design = with(Node.of("atraso", NodeKind.END, "Atraso")
        .attachedTo(Purchase.PAYMENT));

    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        change(design, new ProposalJson()
            .operation("removeStep", "nodeId", Purchase.PAYMENT)
            .operation("setOutcome", "nodeId", "atraso", "value",
                "expired")));
  }

  @Test
  void refusesToRemoveAStepThatDoesNotExist() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE, change(
        new ProposalJson().operation("removeStep", "nodeId", "nenhum")));
  }

  @Test
  void refusesToRemoveTheStepThatTheSameProposalCreates() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT, change(new ProposalJson()
        .operation("addStep", "id", "novo", "kind", "end", "label", "Outro")
        .operation("removeStep", "nodeId", "novo")));
  }

  @Test
  void refusesToRemoveTheStepThatTheSameProposalChanges() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT, change(new ProposalJson()
        .operation("renameStep", "nodeId", Purchase.PAYMENT, "label", "Pagar")
        .operation("removeStep", "nodeId", Purchase.PAYMENT)));
  }

  @Test
  void refusesToChangeTheStepThatTheSameProposalRemoves() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        change(new ProposalJson()
            .operation("removeStep", "nodeId", Purchase.PAYMENT)
            .operation("setDeadline", "nodeId", Purchase.PAYMENT, "value",
                "2 days")));
  }

  @Test
  void refusesToRemoveAnApproval() {
    assertRefused(SuggestionFailure.APPROVAL_REMOVED,
        change(new ProposalJson().operation("removeStep", "nodeId",
            Purchase.APPROVAL)));
  }

  @Test
  void refusesToTakeAnApprovalOutOfThePathByAnotherLink() {
    assertRefused(SuggestionFailure.APPROVAL_REMOVED,
        change(new ProposalJson().operation("reconnect", "edgeId",
            LINK_FROM_REQUEST, "targetId", Purchase.END)));
  }

  @Test
  void refusesToRemoveAStepWhoseDataAConditionStillReads() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        change(withoutTheRequest()));
  }

  @Test
  void renamesAStepWhoseDataAConditionReads() {
    assertAccepted(change(new ProposalJson().operation("renameStep", "nodeId",
        Purchase.REQUEST, "label", "Nome bem diferente")));
  }

  @Test
  void removesTheFirstOfTwoStepsWithTheSameNameWhenTheSecondIsRead() {
    ProposalJson withoutTheTwin = new ProposalJson().operation("removeStep",
        "nodeId", "gemea");

    assertAccepted(change(withATwinBefore("etapas.pedido_2.valor > 1000"),
        withoutTheTwin));
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE, change(
        withATwinBefore("etapas.pedido.valor > 1000"), withoutTheTwin));
  }

  @Test
  void acceptsAnAnswerThatOnlySaysWhatWasLeftOut() {
    ProposalVerdict verdict = review(Purchase.graph())
        .of(new ProposalJson().limitation("Não há atividade que faça isso.")
            .explained(""));

    assertAccepted(verdict);
    assertEquals(List.of("Não há atividade que faça isso."),
        verdict.proposal().explanation().limitations());
  }

  @Test
  void removesAStepWhenTheConditionThatReadItIsRewritten() {
    assertAccepted(change(withoutTheRequest()
        .operation("addStep", "id", "novo", "kind", "human-task", "label",
            "Cotação")
        .operation("addField", "id", "total", "nodeId", "novo", "label",
            "Total", "fieldType", "number", "key", "total", "required", true)
        .operation("connect", "nodeId", Purchase.START, "port", "out",
            "targetId", "novo")
        .operation("connect", "nodeId", "novo", "port", "out", "targetId",
            Purchase.DECISION)
        .operation("setBranchComparison", "nodeId", Purchase.DECISION,
            "branchId", Purchase.HIGH, "dataNodeId", "novo", "dataKey",
            "total", "operator", ">", "value", "1000")));
  }

  @Test
  void acceptsTheRemovalAsAPartBeforeTheConditionIsRewritten() {
    assertEquals(Optional.empty(),
        Optional.ofNullable(review(Purchase.graph())
            .ofUnfinished(ProposalContract.read(withoutTheRequest().build()))
            .refusal()));
  }

  @Test
  void refusesTwoRulesForTheSameStep() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT, change(new ProposalJson()
        .operation("setDeadline", "nodeId", Purchase.PAYMENT, "value",
            "2 days")
        .operation("setDeadline", "nodeId", Purchase.PAYMENT, "value",
            "3 days")));
  }

  @Test
  void refusesExamples() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT, change(new ProposalJson()
        .operation("renameStep", "nodeId", Purchase.PAYMENT, "label", "Pagar")
        .example(Purchase.REQUEST, "valor", "10", Purchase.HIGH, false)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"completed", "rejected", "cancelled", "expired"})
  void definesHowTheProcessEnds(String outcome) {
    ProposalVerdict verdict = change(new ProposalJson().operation(
        "setOutcome", "nodeId", Purchase.REFUSED, "value", outcome));

    assertAccepted(verdict);
    assertEquals(outcome, verdict.proposal().changedSteps().get(0).after()
        .get("outcome"));
  }

  @Test
  void definesAnOutcomeWithAName() {
    ProposalVerdict verdict = change(
        new ProposalJson().operation("setOutcome", "nodeId",
            Purchase.REFUSED, "value", "other", "label", "Devolvido"));

    assertAccepted(verdict);
    assertEquals("Devolvido", verdict.proposal().changedSteps().get(0)
        .after().get("outcomeLabel"));
  }

  @Test
  void refusesAnOutcomeOutsideTheList() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        change(new ProposalJson().operation("setOutcome", "nodeId",
            Purchase.REFUSED, "value", "inventado")));
  }

  @Test
  void refusesTheOtherOutcomeWithoutAName() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        change(new ProposalJson().operation("setOutcome", "nodeId",
            Purchase.REFUSED, "value", "other")));
  }

  @Test
  void refusesANameForAnOutcomeOfTheList() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        change(new ProposalJson().operation("setOutcome", "nodeId",
            Purchase.REFUSED, "value", "rejected", "label", "Devolvido")));
  }

  @Test
  void refusesAnOutcomeInAStepThatIsNotAnEnd() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        change(new ProposalJson().operation("setOutcome", "nodeId",
            Purchase.PAYMENT, "value", "rejected")));
  }

  @Test
  void refusesTwoOutcomesForTheSameEndInADescription() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        new ProposalReview(SuggestionIntent.DESCRIBE_PROCESS,
            SuggestionSelection.nothing(), Graph.empty())
            .of(new ProposalJson()
                .operation("addStep", "id", "f", "kind", "end", "label",
                    "Fim")
                .operation("setOutcome", "nodeId", "f", "value", "completed")
                .operation("setOutcome", "nodeId", "f", "value", "rejected")
                .build()));
  }

  @Test
  void createsAFieldInAnApproval() {
    assertAccepted(change(new ProposalJson().operation("addField", "id",
        "nota", "nodeId", Purchase.APPROVAL, "label", "Condições",
        "fieldType", "long-text", "key", "condicoes")));
  }

  @Test
  void onlyTheRequestToChangeAProcessReplacesWhatExists() {
    for (SuggestionIntent intent : SuggestionIntent.values()) {
      for (OperationType operation : OperationType.replacingWhatExists()) {
        assertEquals(intent == SuggestionIntent.CHANGE_PROCESS,
            intent.allows(operation), intent + " " + operation);
      }
    }
  }

  @Test
  void asksForThePermissionToUpdateProcesses() {
    assertEquals(AssistancePermission.UPDATE_PROCESSES,
        SuggestionIntent.CHANGE_PROCESS.permission());
  }

  @ParameterizedTest
  @EnumSource(SuggestionIntent.class)
  void onlyTheTwoDrawingIntentsDrawTheLevel(SuggestionIntent intent) {
    boolean draws = intent == SuggestionIntent.DESCRIBE_PROCESS
        || intent == SuggestionIntent.CHANGE_PROCESS;

    assertEquals(draws, intent.drawsTheLevel());
  }

  @Test
  void theModelSeesHowAnEndFinishesAndWhatAnAutomatedStepRuns() {
    Node end = Node.of("f", NodeKind.END, "Fim")
        .with(NodeField.OUTCOME, "other")
        .with(NodeField.OUTCOME_LABEL, "Devolvido");
    Graph design = Graph.of(List.of(end), List.of());

    Map<String, Object> shown = ModelInput.stepOf(
        SharedDesign.of(SuggestionIntent.CHANGE_PROCESS,
            SuggestionSelection.nothing(), design),
        end, false);

    assertEquals("other", shown.get("outcome"));
    assertEquals("Devolvido", shown.get("outcomeLabel"));
    assertFalse(shown.containsKey("activity"));
  }

  @Test
  void theInstructionNeverNamesAnActivityOfTheCatalog() {
    String instruction = ModelInstructions
        .of(SuggestionIntent.CHANGE_PROCESS);

    assertTrue(instruction.contains("activities"));
    assertFalse(instruction.toLowerCase().contains("mail"));
  }

  private static ProposalJson withoutTheRequest() {
    return new ProposalJson().operation("removeStep", "nodeId",
        Purchase.REQUEST).question("O que vem no lugar?", "");
  }

  /** Dois blocos "Pedido": o primeiro fica com a chave sem número. */
  private static Graph withATwinBefore(String condition) {
    List<Node> nodes = new ArrayList<>(Purchase.graph().nodes());
    Node read = Purchase.graph().node(Purchase.REQUEST).orElseThrow();
    nodes.add(0, new Node("gemea", read.kind(), read.label(), read.laneId(),
        read.parentId(), read.data()));
    nodes.replaceAll(node -> node.id().equals(Purchase.DECISION)
        ? node.with(NodeField.BRANCHES,
            List.of(new Branch(Purchase.HIGH, "Acima do limite", condition,
                null),
                new Branch(Purchase.NORMAL, "Dentro do limite", null,
                    null)))
        : node);
    return Graph.of(nodes, Purchase.graph().edges());
  }

  private static Graph with(Node added) {
    List<Node> nodes = new ArrayList<>(Purchase.graph().nodes());
    nodes.add(added);
    return Graph.of(nodes, Purchase.graph().edges());
  }

  private static ProposalVerdict change(ProposalJson proposal) {
    return change(Purchase.graph(), proposal);
  }

  private static ProposalVerdict change(Graph design, ProposalJson proposal) {
    return review(design).of(proposal.build());
  }

  private static ProposalReview review(Graph design) {
    SuggestionSelection nothing = SuggestionSelection.nothing();
    return new ProposalReview(SuggestionIntent.CHANGE_PROCESS, nothing,
        SharedDesign.of(SuggestionIntent.CHANGE_PROCESS, nothing, design));
  }

  private static void assertAccepted(ProposalVerdict verdict) {
    assertNull(verdict.refusal());
  }

  private static void assertRefused(SuggestionFailure expected,
      ProposalVerdict verdict) {
    assertEquals(expected, verdict.refusal());
  }
}
