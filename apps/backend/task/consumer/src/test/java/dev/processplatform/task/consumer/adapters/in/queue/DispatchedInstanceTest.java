package dev.processplatform.task.consumer.adapters.in.queue;

import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.JSON;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.dispatched;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.event;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.StepInstance;
import dev.processplatform.process.graph.domain.model.StepRepetition;

/** A instância da etapa que se repete, lida do {@code task.dispatched.v1}. */
class DispatchedInstanceTest {

  private static Optional<StepInstance> read(String repetition)
      throws JsonProcessingException {
    ObjectNode body = dispatched("token-1");
    body.set("repetition", JSON.readTree(repetition.replace('\'', '"')));
    return Dispatches
        .of(InboxMessage.of(event("task.dispatched.v1", "evt-1", 3, body)))
        .form().repetition();
  }

  @Test
  void theTaskOfAStepThatHappensOnceHasNoInstance()
      throws JsonProcessingException {
    assertEquals(Optional.empty(), Dispatches.of(InboxMessage.of(event(
        "task.dispatched.v1", "evt-1", 3, dispatched("token-1")))).form()
        .repetition());
    assertEquals(Optional.empty(), read("null"));
  }

  @Test
  void readsTheInstanceWithoutItem() throws JsonProcessingException {
    assertEquals(
        Optional.of(new StepInstance(StepRepetition.Mode.SEQUENTIAL, 2, 3,
            null)),
        read("{'mode':'sequential','loopCounter':2,"
            + "'instancesToGenerate':3}"));
  }

  @Test
  void readsTheTextTheNumberAndTheRowOfTheItem()
      throws JsonProcessingException {
    assertEquals("Gráfica Sul", itemOf("'Gráfica Sul'"));
    assertEquals(3, itemOf("3"));
    assertEquals(Map.of("nome", "Gráfica Sul", "limite", 1500, "nacional",
        true), itemOf("{'nome':'Gráfica Sul','limite':1500,'nacional':true}"));
  }

  private static Object itemOf(String item) throws JsonProcessingException {
    return read("{'mode':'parallel','loopCounter':1,"
        + "'instancesToGenerate':3,'item':" + item + "}").orElseThrow()
        .item();
  }

  @Test
  void refusesAnUnknownModeAndAnInstanceOutOfTheTotal() {
    assertThrows(IllegalArgumentException.class, () -> read(
        "{'mode':'random','loopCounter':1,'instancesToGenerate':3}"));
    assertThrows(IllegalArgumentException.class, () -> read(
        "{'mode':'parallel','loopCounter':4,'instancesToGenerate':3}"));
  }
}
