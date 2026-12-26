package dev.processplatform.task.persistence;

import static dev.processplatform.task.persistence.MockedDynamo.await;
import static dev.processplatform.task.persistence.TaskSamples.RUN;
import static dev.processplatform.task.persistence.TaskSamples.TASK;
import static dev.processplatform.task.persistence.TaskSamples.WORKSPACE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.ProcessData.Field;
import dev.processplatform.task.core.domain.model.ProcessData.Step;
import dev.processplatform.task.core.domain.model.ProcessData.Subfield;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskFact.TaskOpened;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.Put;

/** Os dados do processo no item próprio, gravado com a tarefa. */
class DynamoProcessDataTest {

  private static final Field ITEM = new Field("f-item", "Item", "text",
      Optional.empty(), List.of(), "Notebook");
  private static final ProcessData DATA = new ProcessData(List.of(ITEM),
      List.of(new Step("order", "Registrar pedido", List.of(ITEM))), 2);

  private final MockedDynamo dynamo = new MockedDynamo();
  private final DynamoTasks tasks = dynamo.tasks();

  private List<Put> created(ProcessData data) {
    dynamo.acceptsWrites();
    HumanTask fresh = TaskSamples.revised(TaskSamples.openTask(),
        Revision.unsaved());
    TaskOpened opened = new TaskOpened(
        TaskSamples.occurrence("system", "evt-dispatch"), "r-1", "token-1",
        "c-1", "b-1", "p-buy", 2, "approve", "Aprovar");
    await(tasks.create(WORKSPACE, Change.of(fresh, opened), data,
        RunStatus.unknown(RUN),
        TaskSamples.context(Actor.system(), "evt-dispatch")));
    return dynamo.puts();
  }

  private static List<Put> dataAmong(List<Put> puts) {
    return puts.stream()
        .filter(put -> "DATA".equals(put.item().get("sk").s())).toList();
  }

  private static ProcessData readBack(ProcessData data) {
    return ProcessDataItem
        .toData(ProcessDataItem.of(WORKSPACE, TASK, data));
  }

  private static ProcessData with(Field field) {
    return new ProcessData(List.of(field), List.of(), 0);
  }

  @Test
  void createsTheDataInTheSameTransactionOfTheTask() {
    List<Put> data = dataAmong(created(DATA));

    assertEquals(1, data.size());
    assertEquals(ProcessDataItem.of(WORKSPACE, TASK, DATA),
        data.getFirst().item());
    assertNull(data.getFirst().conditionExpression());
  }

  @Test
  void writesNoItemForATaskWithoutData() {
    assertEquals(List.of(), dataAmong(created(ProcessData.NONE)));
  }

  @Test
  void keepsTheDataOutOfTheTaskAndOfTheOutbox() {
    for (Put put : created(DATA)) {
      boolean ofData = "DATA".equals(put.item().get("sk").s());
      assertEquals(ofData, put.item().toString().contains("Notebook"),
          () -> "o item " + put.item().get("sk"));
    }
  }

  @Test
  void keepsTheDataInThePartitionOfTheTaskWithoutIndexKeys() {
    Map<String, AttributeValue> item = ProcessDataItem.of(WORKSPACE, TASK,
        DATA);

    assertEquals("WS#w-1#TASK#r-1.token-1", item.get("pk").s());
    assertEquals(Set.of("pk", "sk", "data"), item.keySet());
  }

  @Test
  void readsTheDataWithAStrongRead() {
    dynamo.reads(ProcessDataItem.of(WORKSPACE, TASK, DATA));

    ProcessData found = await(tasks.processData(WORKSPACE, TASK));

    GetItemRequest sent = dynamo.get();
    assertEquals(DATA, found);
    assertTrue(sent.consistentRead());
    assertEquals(ProcessDataItem.keyOf(WORKSPACE, TASK), sent.key());
  }

  @Test
  void readsNoDataFromATaskThatHasNone() {
    dynamo.readsNothing();

    assertEquals(ProcessData.NONE,
        await(tasks.processData(WORKSPACE, TASK)));
  }

  @Test
  void readsBackTheDecimalWithoutPassingThroughDouble() {
    ProcessData data = with(new Field("f-amount", "Valor", "number",
        Optional.empty(), List.of(), new BigDecimal("18500.50")));

    assertEquals(data, readBack(data));
  }

  @Test
  void readsBackTheListWithTheItemThatHasNoValue() {
    ProcessData data = with(new Field("f-tags", "Marcas", "list",
        Optional.of("text"), List.of(), Arrays.asList("Alfa", null)));

    assertEquals(data, readBack(data));
  }

  @Test
  void readsBackTheGroupWithItsSubfieldsAndItsRows() {
    ProcessData data = with(new Field("f-costs", "Centros de custo", "group",
        Optional.empty(), List.of(new Subfield("s-area", "Área", "text")),
        List.of(Map.of("s-area", "TI"))));

    assertEquals(data, readBack(data));
  }

  @Test
  void leavesTheCountOutWhenNoFieldWasCut() {
    String stored = ProcessDataItem.of(WORKSPACE, TASK, with(ITEM))
        .get("data").s();

    assertFalse(stored.contains("omittedFields"));
  }
}
