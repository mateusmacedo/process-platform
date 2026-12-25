package dev.processplatform.run.worker.adapters.out.engine;

import static dev.processplatform.process.graph.domain.model.MessageGraphs.CANCELLED;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.ORDER;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.receiving;
import static dev.processplatform.process.graph.domain.model.MessageGraphs.sequence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.worker.adapters.in.engine.RunView;
import dev.processplatform.run.worker.adapters.in.engine.WorkflowRig;
import io.smallrye.mutiny.groups.UniAwait;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.client.UpdateOptions;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowStub;
import io.temporal.client.WorkflowUpdateException;
import io.temporal.failure.ApplicationFailure;

/** A entrega da mensagem à ativação de uma execução, pelo update. */
class MessageDeliveryTest {

  private static final Duration WAIT = Duration.ofSeconds(10);
  private static final RunId RUN = new RunId("r-1");

  private static AddressedMessage message(String name,
      Map<String, Object> values) {
    return new AddressedMessage("m-1", "evt-1", "token-1", name, values);
  }

  private static MessageVerdict deliver(WorkflowRig rig,
      AddressedMessage message) {
    return new TemporalExecutionEngine(rig.client(), null)
        .deliver(RUN, message).await().atMost(WAIT);
  }

  @Test
  void theAwaitedMessageIsAcceptedAndTheRepeatedHasTheSameVerdict() {
    AddressedMessage wrong = message(ORDER, Map.of("numero", "sete"));
    try (WorkflowRig rig = WorkflowRig.of(
        sequence(receiving("r", "pedido", "origem"),
            receiving("next", "cancelado")),
        Semantics.CURRENT)) {
      rig.start("r-1", List.of());
      rig.activities().nextProjection();
      MessageVerdict first = deliver(rig, wrong);
      rig.activities().nextProjection();

      assertEquals(new Accepted(List.of("numero")), first);
      assertEquals(first, deliver(rig, wrong));
    }
  }

  @Test
  void theMessageNobodyAwaitsIsRejectedAndTheClosedRunSaysSo() {
    try (WorkflowRig rig = WorkflowRig.of(
        sequence(receiving("r", "cancelado")), Semantics.CURRENT)) {
      rig.start("r-1", List.of());
      rig.activities().nextProjection();

      assertEquals(new Rejected(Rejected.Reason.ACTIVATION_NOT_WAITING),
          deliver(rig, message(ORDER, Map.of())));
      deliver(rig, message(CANCELLED, Map.of()));
      rig.stub("r-1").getResult(RunView.class);
      assertEquals(new Rejected(Rejected.Reason.RUN_CLOSED),
          deliver(rig, new AddressedMessage("m-2", "evt-2", "token-1",
              CANCELLED, Map.of())));
    }
  }

  private static WorkflowUpdateException refusedBy(Throwable cause) {
    return new WorkflowUpdateException(
        WorkflowExecution.getDefaultInstance(), "u-1", "message", cause);
  }

  private static UniAwait<MessageVerdict> refusing(
      WorkflowUpdateException refused) {
    WorkflowClient client = mock(WorkflowClient.class);
    WorkflowStub stub = mock(WorkflowStub.class);
    when(client.newUntypedWorkflowStub("r-1")).thenReturn(stub);
    when(stub.startUpdate(any(UpdateOptions.class),
        any(AddressedMessage.class)))
        .thenThrow(refused);
    return new TemporalExecutionEngine(client, null)
        .deliver(RUN, message(ORDER, Map.of())).await();
  }

  @Test
  void anotherKindOfRefusalFailsForTheQueueToDeliverAgain() {
    UniAwait<MessageVerdict> unknown = refusing(refusedBy(
        ApplicationFailure.newNonRetryableFailure("fora", "outro_tipo")));
    UniAwait<MessageVerdict> withoutType = refusing(
        refusedBy(new IllegalStateException("fora")));

    assertThrows(WorkflowUpdateException.class,
        () -> unknown.atMost(WAIT));
    assertThrows(WorkflowUpdateException.class,
        () -> withoutType.atMost(WAIT));
  }
}
