package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * O que desfazer e quem desfaz a etapa concluída no cancelamento (ADR 0043):
 * só a tarefa humana, a aprovação, a tarefa automatizada e o envio de
 * mensagem compensam.
 */
class RunStepCompensationTest {

  private static final Assignee ROLE = new Assignee("role", "financeiro");

  @Test
  void theFourKindsReadWhatToUndoAndWhoUndoesIt() {
    for (NodeKind kind : List.of(NodeKind.HUMAN_TASK, NodeKind.APPROVAL,
        NodeKind.AUTOMATED_TASK, NodeKind.SEND_MESSAGE)) {
      RunStep step = stepOf(node("h", kind)
          .with(NodeField.COMPENSATION, "  Estornar o pagamento  ")
          .with(NodeField.COMPENSATION_ASSIGNEE, ROLE));

      assertEquals("Estornar o pagamento", step.compensation(), kind.value());
      assertEquals(new StepAssignee(StepAssignee.Kind.ROLE, "financeiro"),
          step.compensationAssignee(), kind.value());
    }
  }

  @Test
  void aStepWithoutTextDoesNotCompensateAndTheInvalidAssigneeIsLeftOut() {
    RunStep blank = stepOf(node("h", NodeKind.HUMAN_TASK)
        .with(NodeField.COMPENSATION, "   ")
        .with(NodeField.COMPENSATION_ASSIGNEE, new Assignee("role", null)));
    RunStep plain = stepOf(node("h", NodeKind.APPROVAL));

    assertNull(blank.compensation());
    assertNull(blank.compensationAssignee());
    assertNull(plain.compensation());
    assertNull(plain.compensationAssignee());
  }

  @Test
  void otherKindsDoNotCompensate() {
    RunStep task = stepOf(node("t", NodeKind.TASK)
        .with(NodeField.COMPENSATION, "Desfazer")
        .with(NodeField.COMPENSATION_ASSIGNEE, ROLE));

    assertNull(task.compensation());
    assertNull(task.compensationAssignee());
  }

  private static RunStep stepOf(Node node) {
    return RunGraphs.plan(around(node)).step(node.id()).orElseThrow();
  }
}
