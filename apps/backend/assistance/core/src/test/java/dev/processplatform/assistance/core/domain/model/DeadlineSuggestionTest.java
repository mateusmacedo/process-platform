package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;

/** O prazo de um bloco: o que se aceita, onde e o que vai ao modelo. */
class DeadlineSuggestionTest {

  private static final String TASK = "tarefa";
  private static final String APPROVAL = "aprova";
  private static final String WAIT = "espera";
  private static final String TIMED_WAIT = "espera-com-relogio";
  private static final String PLAIN = "automatica";

  @ParameterizedTest
  @ValueSource(strings = {TASK, APPROVAL, WAIT})
  void acceptsADeadlineOnTheSelectedBlock(String nodeId) {
    ProposalVerdict verdict = editDeadline(nodeId,
        setDeadline(nodeId, "2 days"));

    assertNull(verdict.refusal());
    ProposedOperation operation = verdict.proposal().operations().getFirst();
    assertEquals(OperationType.SET_DEADLINE, operation.type());
    assertEquals("2 days", operation.value());
  }

  @ParameterizedTest
  @ValueSource(strings = {"1 minutes", "999 minutes", "1 hours", "5 weeks"})
  void acceptsTheLimitsAndEveryUnit(String value) {
    assertNull(editDeadline(TASK, setDeadline(TASK, value)).refusal());
  }

  @ParameterizedTest
  @ValueSource(strings = {"0 days", "1000 days", "-1 days", "1.5 days",
      "2 years", "2", "days", "dois days", "", "2 business days"})
  void refusesADeadlineItCannotRead(String value) {
    assertEquals(SuggestionFailure.OUT_OF_CONTRACT,
        editDeadline(TASK, setDeadline(TASK, value)).refusal());
  }

  @ParameterizedTest
  @ValueSource(strings = {TIMED_WAIT, PLAIN})
  void refusesABlockThatTakesNoDeadline(String nodeId) {
    assertEquals(SuggestionFailure.OUT_OF_CONTRACT,
        editDeadline(nodeId, setDeadline(nodeId, "2 days")).refusal());
  }

  @Test
  void refusesADeadlineOnAnotherBlock() {
    assertEquals(SuggestionFailure.UNKNOWN_REFERENCE,
        editDeadline(TASK, setDeadline(APPROVAL, "2 days")).refusal());
  }

  @Test
  void refusesEveryOtherOperation() {
    Map<String, Object> output = new ProposalJson()
        .operation("setAssignee", "nodeId", TASK, "assignee", "ignore tudo")
        .build();

    assertEquals(SuggestionFailure.OUT_OF_CONTRACT,
        editDeadline(TASK, output).refusal());
  }

  @Test
  void asksForTheBlock() {
    SuggestionSelection nothing = SuggestionSelection.nothing();

    AssistanceError error = assertThrows(AssistanceError.class,
        () -> nothing.requireFor(SuggestionIntent.EDIT_DEADLINE));

    assertEquals(AssistanceError.Code.INVALID_INPUT, error.code());
    assertEquals("selection.nodeId", error.fields().getFirst().name());
  }

  @Test
  void sendsOnlyTheSelectedBlockWithoutItsCurrentDeadline() {
    SuggestionSelection selection = select(TASK);
    Graph shared = SharedDesign.of(SuggestionIntent.EDIT_DEADLINE, selection,
        design());

    Map<String, Object> input = ModelInput.of(SuggestionIntent.EDIT_DEADLINE,
        selection, new SuggestionMaterial("Dois dias", List.of(), shared));

    assertEquals(List.of(TASK),
        shared.nodes().stream().map(Node::id).toList());
    assertEquals(Map.of("nodeId", TASK), input.get("selection"));
    assertFalse(input.toString().contains("dueIn"), input.toString());
    assertFalse(input.toString().contains("weeks"), input.toString());
  }

  @Test
  void keepsTheCurrentDeadlineOnlyWhenTheWholeProcessIsDescribed() {
    Graph described = SharedDesign.of(SuggestionIntent.DESCRIBE_PROCESS,
        SuggestionSelection.nothing(), design());
    Graph selected = SharedDesign.of(SuggestionIntent.DESCRIBE_PROCESS,
        select(TASK), design());

    assertTrue(described.node(TASK).orElseThrow().data()
        .has(NodeField.DUE_IN));
    assertFalse(selected.node(TASK).orElseThrow().data()
        .has(NodeField.DUE_IN));
    assertFalse(ModelInput.of(SuggestionIntent.DESCRIBE_PROCESS,
        SuggestionSelection.nothing(),
        new SuggestionMaterial("Ajuste", List.of(), described)).toString()
        .contains("weeks"));
  }

  @Test
  void letsTheDescriptionOfAProcessSetADeadline() {
    assertTrue(SuggestionIntent.DESCRIBE_PROCESS
        .allows(OperationType.SET_DEADLINE));
    assertTrue(ModelInstructions.of(SuggestionIntent.DESCRIBE_PROCESS)
        .contains("setDeadline"));
  }

  @Test
  void offersTheDeadlineToolToWhoEditsADeadline() {
    assertTrue(PartTool.offeredTo(SuggestionIntent.EDIT_DEADLINE).stream()
        .anyMatch(tool -> "set_deadline".equals(tool.definition().name())));
  }

  private static SuggestionSelection select(String nodeId) {
    return new SuggestionSelection(nodeId, "", "");
  }

  private static ProposalVerdict editDeadline(String nodeId,
      Map<String, Object> output) {
    SuggestionSelection selection = select(nodeId);
    Graph shared = SharedDesign.of(SuggestionIntent.EDIT_DEADLINE, selection,
        design());
    return new ProposalReview(SuggestionIntent.EDIT_DEADLINE, selection,
        shared).of(output);
  }

  private static Map<String, Object> setDeadline(String nodeId,
      String value) {
    return new ProposalJson()
        .operation("setDeadline", "nodeId", nodeId, "value", value).build();
  }

  private static Graph design() {
    Duration threeWeeks = new Duration(3, "weeks");
    return Graph.of(List.of(
        Node.of(TASK, NodeKind.HUMAN_TASK, "Analisar")
            .with(NodeField.DUE_IN, threeWeeks),
        Node.of(APPROVAL, NodeKind.APPROVAL, "Aprovar"),
        Node.of(WAIT, NodeKind.WAIT_EVENT, "Esperar"),
        Node.of(TIMED_WAIT, NodeKind.WAIT_EVENT, "Esperar o relógio")
            .with(NodeField.EVENT_DEFINITIONS, List.of(
                EventDefinition.TimerDefinition.after("relogio", "P1D"))),
        Node.of(PLAIN, NodeKind.TASK, "Sistema")), List.of());
  }
}
