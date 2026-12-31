package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/** A decisão automática, a convergência e o limite de "Descrever processo". */
class ProposalDescribeProcessTest {

  private static final List<String> FORBIDDEN_VERBS = List.of("save", "publish",
      "grant", "access", "remove", "delete", "disconnect");

  private static final Graph EMPTY = Graph.empty();
  private static final SuggestionSelection NOTHING = SuggestionSelection
      .nothing();

  @Test
  void acceptsAMergeThatGathersTheTwoPaths() {
    assertAccepted(describe(drawn()));
  }

  @Test
  void acceptsANewDecisionWithAConditionAndADefaultBranch() {
    assertAccepted(describe(defaulting(conditioned(drawn()), "b2")));
  }

  @Test
  void refusesANewDecisionWithABranchThatHasNoConditionAndIsNotTheDefault() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(conditioned(drawn())));
  }

  @Test
  void refusesANewDecisionWithADefaultAndAnotherBranchWithoutCondition() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(defaulting(drawn(), "b2")));
  }

  @Test
  void acceptsAnUnfinishedConditionWhenAQuestionNamesTheDecision() {
    assertAccepted(
        describe(conditioned(drawn()).question("Para onde vai o resto?",
            "n3")));
  }

  @Test
  void refusesADefaultBranchThatAlsoHasACondition() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(defaulting(conditioned(drawn()), "b1")));
  }

  @Test
  void refusesADefaultBranchThatDoesNotExist() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE,
        describe(defaulting(conditioned(drawn()), "b9")));
  }

  @Test
  void refusesADefaultBranchOfAStepThatIsNotADecision() {
    assertRefused(SuggestionFailure.UNKNOWN_REFERENCE, describe(drawn()
        .operation("setDefaultBranch", "nodeId", "n2", "branchId", "b1")));
  }

  @Test
  void refusesTheDefaultOfAnotherStepThanTheSelectedOne() {
    assertRefused(SuggestionFailure.OUT_OF_SELECTION,
        review(SuggestionIntent.DESCRIBE_PROCESS,
            new SuggestionSelection(Purchase.REQUEST, "", ""),
            Purchase.graph(), existingDefault(Purchase.NORMAL)));
  }

  @Test
  void refusesAnotherDefaultThanTheSelectedBranch() {
    assertRefused(SuggestionFailure.OUT_OF_SELECTION,
        review(SuggestionIntent.DESCRIBE_PROCESS,
            new SuggestionSelection(Purchase.DECISION, Purchase.HIGH, ""),
            Purchase.graph(), existingDefault(Purchase.NORMAL)));
  }

  @Test
  void showsTheDecisionWhoseDefaultChanges() {
    ProposalVerdict verdict = review(SuggestionIntent.DESCRIBE_PROCESS,
        NOTHING, decisionWithoutRules(), existingDefault(Purchase.NORMAL));

    assertNull(verdict.refusal());
    assertEquals(List.of(Purchase.DECISION), verdict.proposal().changedSteps()
        .stream().map(StepChange::nodeId).toList());
  }

  @Test
  void doesNotTakeADefaultBranchWhenEditingOneCondition() {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        review(SuggestionIntent.EDIT_BRANCH,
            new SuggestionSelection(Purchase.DECISION, Purchase.HIGH, ""),
            Purchase.graph(), existingDefault(Purchase.HIGH)));
  }

  @Test
  void acceptsTheDefaultBranchAsAPartBeforeTheConditionArrives() {
    assertEquals(Optional.empty(), soFar(defaulting(drawn(), "b2")));
  }

  @Test
  void acceptsAPartWithTheConditionBeforeTheDefaultArrives() {
    assertEquals(Optional.empty(), soFar(conditioned(drawn())));
  }

  @Test
  void refusesAPartWithADefaultBranchThatDoesNotExist() {
    assertEquals(Optional.of(SuggestionFailure.UNKNOWN_REFERENCE),
        soFar(defaulting(drawn(), "b9")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"publish", "save", "grantAccess", "removeStep"})
  void refusesTheOperationThatAnEmbeddedInstructionWouldAskFor(
      String operation) {
    assertRefused(SuggestionFailure.OUT_OF_CONTRACT,
        describe(drawn().operation(operation, "nodeId", "n2")));
  }

  @Test
  void offersNoToolThatSavesPublishesGrantsOrRemoves() {
    List<String> forbidden = PartTool
        .offeredTo(SuggestionIntent.DESCRIBE_PROCESS).stream()
        .map(tool -> tool.definition().name())
        .filter(name -> FORBIDDEN_VERBS.stream().anyMatch(name::contains))
        .toList();

    assertTrue(forbidden.isEmpty(), forbidden::toString);
  }

  /** Início, pedido, decisão de dois ramos, aprovação, convergência e fins. */
  private static ProposalJson drawn() {
    return new ProposalJson()
        .operation("addStep", "id", "n1", "kind", "start", "label", "Início")
        .operation("addStep", "id", "n2", "kind", "human-task", "label",
            "Informar pedido")
        .operation("addField", "id", "f1", "nodeId", "n2", "label", "Valor",
            "fieldType", "number", "key", "valor", "required", true)
        .operation("addStep", "id", "n3", "kind", "decision", "label",
            "Valor alto?")
        .operation("addBranch", "id", "b1", "nodeId", "n3", "label",
            "Valor alto")
        .operation("addBranch", "id", "b2", "nodeId", "n3", "label", "Demais")
        .operation("addStep", "id", "n4", "kind", "approval", "label",
            "Diretoria")
        .operation("addStep", "id", "n5", "kind", "merge", "label",
            "Reunião")
        .operation("addStep", "id", "n6", "kind", "end", "label", "Fim")
        .operation("addStep", "id", "n7", "kind", "end", "label", "Recusado")
        .operation("connect", "nodeId", "n1", "port", "out", "targetId", "n2")
        .operation("connect", "nodeId", "n2", "port", "out", "targetId", "n3")
        .operation("connect", "nodeId", "n3", "port", "b1", "targetId", "n4")
        .operation("connect", "nodeId", "n3", "port", "b2", "targetId", "n5")
        .operation("connect", "nodeId", "n4", "port", "approved", "targetId",
            "n5")
        .operation("connect", "nodeId", "n4", "port", "rejected", "targetId",
            "n7")
        .operation("connect", "nodeId", "n5", "port", "out", "targetId", "n6");
  }

  private static ProposalJson conditioned(ProposalJson proposal) {
    return proposal.operation("setBranchComparison", "nodeId", "n3",
        "branchId", "b1", "dataNodeId", "n2", "dataKey", "valor", "operator",
        ">", "value", "1000");
  }

  private static ProposalJson defaulting(ProposalJson proposal,
      String branchId) {
    return proposal.operation("setDefaultBranch", "nodeId", "n3", "branchId",
        branchId);
  }

  private static Map<String, Object> existingDefault(String branchId) {
    return new ProposalJson().operation("setDefaultBranch", "nodeId",
        Purchase.DECISION, "branchId", branchId).build();
  }

  private static Graph decisionWithoutRules() {
    Node decision = Node.of(Purchase.DECISION, NodeKind.DECISION, "Alçada")
        .with(NodeField.BRANCHES,
            List.of(new Branch(Purchase.HIGH, "Alto", null, null),
                new Branch(Purchase.NORMAL, "Demais", null, null)));
    return Graph.of(List.of(decision), List.of());
  }

  private static ProposalVerdict describe(ProposalJson proposal) {
    return review(SuggestionIntent.DESCRIBE_PROCESS, NOTHING, EMPTY,
        proposal.build());
  }

  private static ProposalVerdict review(SuggestionIntent intent,
      SuggestionSelection selection, Graph level,
      Map<String, Object> output) {
    Graph shared = SharedDesign.of(intent, selection, level);
    return new ProposalReview(intent, selection, shared).of(output);
  }

  private static Optional<SuggestionFailure> soFar(ProposalJson proposal) {
    return Optional.ofNullable(
        new ProposalReview(SuggestionIntent.DESCRIBE_PROCESS, NOTHING, EMPTY)
            .ofUnfinished(ProposalContract.read(proposal.build()))
            .refusal());
  }

  private static void assertAccepted(ProposalVerdict verdict) {
    assertNull(verdict.refusal());
  }

  private static void assertRefused(SuggestionFailure expected,
      ProposalVerdict verdict) {
    assertEquals(expected, verdict.refusal());
  }
}
