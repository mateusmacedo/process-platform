package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sending;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.customerOf;
import static dev.processplatform.process.graph.domain.model.StructureGraphs.itemOf;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StructureGraphs;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.MessageSent;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;

/** O objeto e a lista da mensagem, da chegada à tarefa e ao envio seguinte. */
class InterpreterWorkflowStructuredDataTest {

  private static final String RUN = "r-1";
  private static final String READER = "etapas.origem.";

  /**
   * Recebe o pedido, mostra-o a uma pessoa, que o recebe com o assunto lido de
   * dentro dele, e o reenvia com o cliente remontado.
   */
  private static Graph forwarding() {
    return sequence(receiving("r", "pedido", "origem"),
        node("h", NodeKind.HUMAN_TASK).with(NodeField.SUBJECT,
            "'Pedido de ' + " + READER + "cliente.nome"),
        sending("m", "pedido", "numero", READER + "itens.size()",
            "cliente",
            "{'nome': " + READER
                + "cliente.nome, 'endereco': {'cidade': 'Olinda'}}",
            "itens", READER + "itens.filter(i, i.quantidade > 1.0)"))
        .withDeclarations(StructureGraphs.withMessage());
  }

  private static <T extends EffectView> T effectOf(Class<T> type,
      Projection projection) {
    return projection.effects().stream().filter(type::isInstance)
        .map(type::cast).findFirst().orElseThrow();
  }

  /**
   * NOTE: o histórico deste cenário é o {@code structured-payload} do
   * {@link RecordedHistoriesReplayTest}.
   */
  @Test
  void theObjectAndTheListReachTheTaskAndTheNextMessage() {
    try (WorkflowRig rig = WorkflowRig.of(forwarding(), Semantics.CURRENT)) {
      RunWorkflow workflow = rig.start(RUN, List.of());
      rig.activities().nextProjection();
      MessageVerdict.Accepted answer = workflow.message(new AddressedMessage(
          "m-1", "evt-m-1", "token-1", ORDER, StructureGraphs.cargo()));
      Projection received = rig.activities().nextProjection();
      StepOpened opened = effectOf(StepOpened.class, received);
      workflow.decide(InterpreterWorkflowTest.complete("e-1",
          opened.activation(), opened.step()));
      Projection sent = rig.activities().nextProjection();
      RunView done = rig.stub(RUN).getResult(RunView.class);

      assertEquals(List.of(), answer.mismatchedFields());
      assertEquals(customerOf("Ana", "Recife"), received.steps().data()
          .get("r").values().get("origem.cliente"));
      assertEquals("Pedido de Ana", opened.form().brief().subject());
      assertEquals(List.of("numero", "cliente.nome",
          "cliente.endereco.cidade", "itens", "etiquetas"),
          opened.form().brief().data().steps().getFirst().fields().stream()
              .map(TaskBriefView.DataFieldView::id).toList());
      assertEquals(Map.of("numero", 2.0, "cliente",
          customerOf("Ana", "Olinda"), "itens",
          List.of(itemOf("caixa-c", 3.0))),
          effectOf(MessageSent.class, sent).values());
      assertEquals(RunView.COMPLETED, done.status());
      rig.recordHistory(RUN, "structured-payload");
    }
  }
}
