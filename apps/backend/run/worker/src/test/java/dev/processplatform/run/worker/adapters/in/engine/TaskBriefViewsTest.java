package dev.processplatform.run.worker.adapters.in.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.TaskBrief;
import dev.processplatform.process.graph.domain.model.TaskData;
import dev.processplatform.process.graph.domain.model.TaskPresentation;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.FormView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataFieldView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataStepView;
import dev.processplatform.run.worker.adapters.in.engine.TaskBriefView.DataView;

/** O que a pessoa lê na tarefa, na forma do JSON, e o teto dos dados. */
class TaskBriefViewsTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TaskPresentation PLAIN = new TaskPresentation(null,
      null, null, null, List.of());

  private static final FormView SHORT_FORM = formWith("");

  /** A tarefa humana que já abre com o valor dado num campo. */
  private static FormView formWith(String initial) {
    return new FormView("human-task", "complete", List.of(), List.of(),
        List.of(), Map.of("f", initial), null, null);
  }

  private static TaskData.Field text(String id, String value) {
    return new TaskData.Field(id, id, StepField.TEXT, null, List.of(), value);
  }

  private static TaskData.Step step(String id, TaskData.Field... fields) {
    return new TaskData.Step(id, "Etapa " + id, List.of(fields));
  }

  private static DataView shown(TaskData data) {
    return shown(data, SHORT_FORM);
  }

  private static DataView shown(TaskData data, FormView form) {
    return TaskBriefViews.viewOf(new TaskBrief(PLAIN, data), form).data();
  }

  private static DataView shown(TaskData.Step... steps) {
    return shown(new TaskData(List.of(steps), List.of()));
  }

  private static List<String> idsOf(DataView data) {
    List<String> ids = new ArrayList<>();
    for (DataStepView step : data.steps()) {
      for (DataFieldView field : step.fields()) {
        ids.add(step.step() + "." + field.id());
      }
    }
    return ids;
  }

  private static int bytesOf(DataView data) throws JsonProcessingException {
    return JSON.writeValueAsString(data)
        .getBytes(StandardCharsets.UTF_8).length;
  }

  @Test
  void theTaskWithNothingToReadHasNoBrief() throws JsonProcessingException {
    TaskBriefView view = TaskBriefViews
        .viewOf(new TaskBrief(PLAIN, TaskData.NONE), SHORT_FORM);

    assertEquals(TaskBriefView.NONE, view);
    assertEquals("{}", JSON.writeValueAsString(view));
  }

  @Test
  void writesOnlyWhatTheDrawingDefinesAndReadsItBack()
      throws JsonProcessingException {
    TaskPresentation presentation = new TaskPresentation("Pedido 12", 0,
        "Confira", null, List.of());
    TaskData data = new TaskData(
        List.of(step("p", text("item", "Papel"))), List.of());

    TaskBriefView view = TaskBriefViews
        .viewOf(new TaskBrief(presentation, data), SHORT_FORM);
    String json = JSON.writeValueAsString(view);

    assertEquals("{\"subject\":\"Pedido 12\",\"priority\":0,"
        + "\"instructions\":\"Confira\",\"data\":{\"inputs\":[],\"steps\":["
        + "{\"step\":\"p\",\"name\":\"Etapa p\",\"fields\":[{\"id\":\"item\","
        + "\"label\":\"item\",\"type\":\"text\",\"value\":\"Papel\"}]}]}}",
        json);
    assertEquals(view, JSON.readValue(json, TaskBriefView.class));
  }

  @Test
  void keepsTheListTheRowsAndTheItemWithoutValue()
      throws JsonProcessingException {
    TaskData.Field dates = new TaskData.Field("d", "Datas", StepField.LIST,
        "date", List.of(), List.of("2026-12-25"));
    TaskData.Field partners = new TaskData.Field("g", "Sócios",
        StepField.GROUP, null,
        List.of(new TaskData.Subfield("n", "Nome", StepField.TEXT)),
        List.of(Map.of("n", "Ana")));
    TaskData.Field scores = new TaskData.Field("s", "Nota", "number", null,
        List.of(), Arrays.asList(10.0, null));

    DataView data = shown(step("p", dates, partners, scores));

    assertEquals("{\"inputs\":[],\"steps\":[{\"step\":\"p\","
        + "\"name\":\"Etapa p\",\"fields\":[{\"id\":\"d\",\"label\":\"Datas\","
        + "\"type\":\"list\",\"itemType\":\"date\",\"value\":[\"2026-12-25\"]},"
        + "{\"id\":\"g\",\"label\":\"Sócios\",\"type\":\"group\",\"fields\":["
        + "{\"id\":\"n\",\"label\":\"Nome\",\"type\":\"text\"}],"
        + "\"value\":[{\"n\":\"Ana\"}]},{\"id\":\"s\",\"label\":\"Nota\","
        + "\"type\":\"number\",\"value\":[10.0,null]}]}]}",
        JSON.writeValueAsString(data));
  }

  @Test
  void leavesOutTheWholeFieldThatDoesNotFitAndKeepsTheOnesAfterIt()
      throws JsonProcessingException {
    String large = "é".repeat(TaskBriefViews.MAX_DATA_BYTES / 2);

    DataView data = shown(step("a", text("x", "1"), text("grande", large)),
        step("b", text("grande", large)), step("c", text("y", "2")));

    assertEquals(List.of("a.x", "c.y"), idsOf(data));
    assertEquals(2, data.omittedFields());
    assertTrue(
        JSON.writeValueAsString(data).endsWith("\"omittedFields\":2}"));
  }

  @Test
  void theDataNeverPassesTheLimit() throws JsonProcessingException {
    List<TaskData.Step> steps = new ArrayList<>();
    for (int index = 0; index < 400; index++) {
      steps.add(step("s" + index, text("f", "ação\n".repeat(80)),
          text("g", "x")));
    }

    DataView data = shown(steps.toArray(new TaskData.Step[0]));

    int size = bytesOf(data);
    assertTrue(size <= TaskBriefViews.MAX_DATA_BYTES, "ficou com " + size);
    assertTrue(size > TaskBriefViews.MAX_DATA_BYTES - 1024,
        "sobrou espaço: " + size);
    assertEquals(800, idsOf(data).size() + data.omittedFields());
  }

  @Test
  void theInputsTakeTheRoomBeforeTheSteps() {
    String half = "x".repeat(TaskBriefViews.MAX_DATA_BYTES * 2 / 3);
    TaskData data = new TaskData(List.of(step("a", text("x", half))),
        List.of(text("entrada", half)));

    DataView shown = shown(data);

    assertEquals("entrada", shown.inputs().get(0).id());
    assertEquals(List.of(), shown.steps());
    assertEquals(1, shown.omittedFields());
  }

  @Test
  void theDataGiveWayToALongForm() throws JsonProcessingException {
    FormView form = formWith(
        "é".repeat((TaskBriefViews.MAX_DISPATCH_BYTES - 40 * 1024) / 2));
    List<TaskData.Step> steps = new ArrayList<>();
    for (int index = 0; index < 90; index++) {
      steps.add(step("s" + index, text("f", "x".repeat(1024))));
    }
    TaskData data = new TaskData(steps, List.of());

    DataView whole = shown(data);
    DataView cut = shown(data, form);
    int dispatched = JSON
        .writeValueAsString(
            form.withBrief(TaskBriefView.NONE.withData(cut)))
        .getBytes(StandardCharsets.UTF_8).length;

    assertEquals(0, whole.omittedFields());
    assertTrue(cut.omittedFields() > 0);
    assertTrue(dispatched <= TaskBriefViews.MAX_DISPATCH_BYTES,
        "ficou com " + dispatched);
    assertTrue(dispatched > TaskBriefViews.MAX_DISPATCH_BYTES - 2048,
        "sobrou espaço: " + dispatched);
  }

  @Test
  void theFormThatTakesAllTheRoomLeavesOnlyTheCountOfTheData() {
    FormView form = formWith("x".repeat(TaskBriefViews.MAX_DISPATCH_BYTES));

    assertEquals(new DataView(List.of(), List.of(), 1),
        shown(new TaskData(List.of(step("a", text("x", "1"))), List.of()),
            form));
  }

  @Test
  void whenNothingFitsItStillTellsHowMuchWasLeftOut() {
    DataView data = shown(
        step("a", text("x", "x".repeat(TaskBriefViews.MAX_DATA_BYTES))));

    assertEquals(new DataView(List.of(), List.of(), 1), data);
  }

  @Test
  void theFormOfAnEarlierHistoryReadsWithoutTheBrief()
      throws JsonProcessingException {
    String recorded = """
        {"kind":"human-task","resolution":"complete","choices":[],
        "exceptions":[],"fields":[],"initialValues":{}}""";

    EffectView.FormView form = JSON.readValue(recorded,
        EffectView.FormView.class);

    assertNull(form.brief());
    assertFalse(JSON.writeValueAsString(form).contains("brief"));
  }
}
