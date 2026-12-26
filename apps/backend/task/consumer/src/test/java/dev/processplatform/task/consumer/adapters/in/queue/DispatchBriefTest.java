package dev.processplatform.task.consumer.adapters.in.queue;

import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.JSON;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.dispatched;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.event;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.ProcessData.Field;
import dev.processplatform.task.core.domain.model.ProcessData.Step;
import dev.processplatform.task.core.domain.model.ProcessData.Subfield;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskPresentation;
import dev.processplatform.task.core.domain.model.TaskPriority;

/** O que a pessoa lê além do formulário, como a mensagem o traz. */
class DispatchBriefTest {

  private static TaskDispatch read(ObjectNode body) {
    return Dispatches.of(
        InboxMessage.of(event("task.dispatched.v1", "evt-1", 3, body)));
  }

  private static ProcessData dataOf(String processData)
      throws JsonProcessingException {
    ObjectNode body = dispatched("token-1");
    body.set("processData", JSON.readTree(processData.replace('\'', '"')));
    return read(body).data();
  }

  private static Field inputOf(String field) throws JsonProcessingException {
    return dataOf("{'inputs':[" + field + "],'steps':[]}").inputs()
        .getFirst();
  }

  @Test
  void readsTheSubjectTheInstructionsAndTheExpectedResult() {
    ObjectNode body = dispatched("token-1").put("subject", "Compra de Notebook")
        .put("instructions", "Confira o orçamento.")
        .put("expectedResult", "Compra decidida");

    assertEquals(
        new TaskPresentation(Optional.of("Compra de Notebook"),
            Optional.of("Confira o orçamento."),
            Optional.of("Compra decidida")),
        read(body).form().presentation());
  }

  @Test
  void readsThePriorityOfTheDesign() {
    ObjectNode body = dispatched("token-1").put("priority", 1);

    assertEquals(new TaskPriority(1), read(body).priority());
  }

  @Test
  void theMessageBeforeTheseFieldsKeepsTheDefaults() {
    TaskDispatch dispatch = read(dispatched("token-1"));

    assertEquals(TaskPresentation.NONE, dispatch.form().presentation());
    assertEquals(TaskPriority.DEFAULT, dispatch.priority());
    assertEquals(ProcessData.NONE, dispatch.data());
  }

  @Test
  void refusesAPriorityOutOfTheScale() {
    ObjectNode body = dispatched("token-1").put("priority", 11);

    assertThrows(IllegalArgumentException.class, () -> read(body));
  }

  @Test
  void readsWhatEachStepLeftWithItsNameAndTheCount()
      throws JsonProcessingException {
    Field item = new Field("f-item", "Item", "text", Optional.empty(),
        List.of(), "Notebook");

    assertEquals(
        new ProcessData(List.of(),
            List.of(new Step("order", "Registrar pedido", List.of(item))), 2),
        dataOf("{'inputs':[],'steps':[{'step':'order',"
            + "'name':'Registrar pedido','fields':[{'id':'f-item',"
            + "'label':'Item','type':'text','value':'Notebook'}]}],"
            + "'omittedFields':2}"));
  }

  @Test
  void readsTheNumberAndTheMarkAsTheyAre() throws JsonProcessingException {
    assertEquals(3, inputOf("{'id':'n','label':'Quantidade',"
        + "'type':'number','value':3}").value());
    assertEquals(true, inputOf("{'id':'m','label':'Urgente',"
        + "'type':'checkbox','value':true}").value());
  }

  @Test
  void readsTheRowsOfAGroupByTheIdOfTheSubfield()
      throws JsonProcessingException {
    Field group = inputOf("{'id':'g','label':'Centros de custo',"
        + "'type':'group','fields':[{'id':'s-area','label':'Área',"
        + "'type':'text'}],'value':[{'s-area':'TI'}]}");

    assertEquals(List.of(new Subfield("s-area", "Área", "text")),
        group.fields());
    assertEquals(List.of(Map.of("s-area", "TI")), group.value());
  }

  @Test
  void keepsTheItemWithoutValueOfAForEach() throws JsonProcessingException {
    Field answers = inputOf("{'id':'l','label':'Pareceres','type':'list',"
        + "'itemType':'text','value':['sim',null]}");

    assertEquals(Optional.of("text"), answers.itemType());
    assertEquals(Arrays.asList("sim", null), answers.value());
  }

  @Test
  void opensTheTaskWithATypeOfDataItDoesNotKnow()
      throws JsonProcessingException {
    Field unknown = inputOf("{'id':'x','type':'color','value':'azul'}");

    assertEquals("color", unknown.type());
    assertEquals("", unknown.label());
  }
}
