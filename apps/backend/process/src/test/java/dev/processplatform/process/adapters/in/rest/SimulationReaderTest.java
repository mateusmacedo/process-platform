package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.graph.domain.model.RunEscalation;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.StartPoint;

class SimulationReaderTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode json(String text) {
    try {
      return JSON.readTree(text);
    } catch (JsonProcessingException unreadable) {
      throw new IllegalArgumentException(unreadable);
    }
  }

  @Test
  void readsEachKindOfAnswer() {
    List<RunEvent> answers = SimulationReader.answers(json("""
        [{"type":"complete","step":"a","token":"token-1","values":{"f":"x",\
        "n":3,"c":true,"z":null},"note":"ok"},
         {"type":"choose","step":"b","exits":["sim","nao"]},
         {"type":"raise","step":"c","exception":"x","note":"fora do ar"},
         {"type":"activity-result","step":"d","values":{"f-numero":"NF-10"}},
         {"type":"deadline","step":"e","exception":null},
         {"type":"deadline","step":"e","exception":"x"},
         {"type":"message","step":"f","token":"token-9"}]
        """));

    Map<String, Object> filled = new LinkedHashMap<>();
    filled.put("f", "x");
    filled.put("n", 3);
    filled.put("c", true);
    filled.put("z", null);
    assertEquals(List.of(
        new RunEvent.Complete("a", "token-1", filled, "ok"),
        new RunEvent.Choose("b", null, List.of("sim", "nao"), Map.of(), null),
        new RunEvent.Raise("c", null, "x", "fora do ar"),
        new RunEvent.ActivityResult("d", null, Map.of("f-numero", "NF-10")),
        new RunEvent.DeadlineReached("e", null, null),
        new RunEvent.DeadlineReached("e", null, "x"),
        new RunEvent.MessageReceived("f", "token-9")), answers);
  }

  @Test
  void readsTheEscalationOfAChildRun() {
    List<RunEvent> answers = SimulationReader.answers(json("""
        [{"type":"child-escalated","step":"sp","code":"LATE",\
        "values":{"motivo":"fora"}}]
        """));

    assertEquals(
        List.of(new RunEvent.ChildEscalated("sp", null,
            new RunEscalation("LATE", "LATE", Map.of("motivo", "fora")))),
        answers);
  }

  @Test
  void readsASignalFromOutside() {
    List<RunEvent> answers = SimulationReader.answers(json("""
        [{"type":"signal-received","step":"w","signal":"parada.geral",\
        "values":{"motivo":"fora"}}]
        """));

    assertEquals(List.of(new RunEvent.SignalReceived("w", null,
        "parada.geral", Map.of("motivo", "fora"))), answers);
  }

  @Test
  void readsAMessageWithItsNameAndData() {
    List<RunEvent> answers = SimulationReader.answers(json("""
        [{"type":"message-received","step":"r","token":"token-1",\
        "message":"pedido.recebido","values":{"numero":7}},\
        {"type":"message","step":"w"}]
        """));

    assertEquals(List.of(
        new RunEvent.MessageReceived("r", "token-1", "pedido.recebido",
            Map.of("numero", 7)),
        new RunEvent.MessageReceived("w", null)), answers);
  }

  @Test
  void readsTheFailureOfAnActivity() {
    List<RunEvent> answers = SimulationReader.answers(json("""
        [{"type":"activity-failed","step":"a","code":"http_503",\
        "values":{"motivo":"fora"}}]
        """));

    assertEquals(List.of(new RunEvent.ActivityFailed("a", null, "http_503",
        Map.of("motivo", "fora"))), answers);
  }

  @Test
  void readsTheSamplesByStepAndField() {
    Map<String, Map<String, Object>> samples = SimulationReader.input(json(
        """
            {"Pedido":{"f-valor":"1500","f-ok":false},"pay/Cobranca":{}}"""));

    assertEquals(Map.of("f-valor", "1500", "f-ok", false),
        samples.get("Pedido"));
    assertEquals(Map.of(), samples.get("pay/Cobranca"));
  }

  @Test
  void readsAListValueItemByItem() {
    List<RunEvent> answers = SimulationReader.answers(json("""
        [{"type":"complete","step":"a","values":{"f":["x",2,true],"v":[]}}]
        """));

    Map<String, Object> values = ((RunEvent.Complete) answers.get(0))
        .values();
    assertEquals(List.of("x", 2, true), values.get("f"));
    assertEquals(List.of(), values.get("v"));
    assertEquals(Map.of("f", List.of("a")), SimulationReader
        .input(json("{\"a\":{\"f\":[\"a\"]}}")).get("a"));
  }

  @Test
  void readsTheRowsOfAGroupAsObjects() {
    List<RunEvent> answers = SimulationReader.answers(json("""
        [{"type":"complete","step":"a",
          "values":{"g":[{"s1":"Ana","s2":2,"s3":true,"s4":null},{}]}}]
        """));

    Map<String, Object> first = new LinkedHashMap<>();
    first.put("s1", "Ana");
    first.put("s2", 2);
    first.put("s3", true);
    first.put("s4", null);
    assertEquals(List.of(first, Map.of()),
        ((RunEvent.Complete) answers.get(0)).values().get("g"));
  }

  @Test
  void readsAnObjectAndAListInTheLoadOfAnEvent() {
    List<RunEvent> answers = SimulationReader.answers(json("""
        [{"type":"message-received","step":"r","message":"pedido",
          "values":{"cliente":{"nome":"Ana","endereco":{"cidade":"Recife"}},
            "itens":[{"sku":"a","tags":["x"]}],"nada":null}},
         {"type":"signal-received","step":"w","signal":"parada",
          "values":{"cliente":{"nome":"Ana"}}},
         {"type":"child-escalated","step":"sp","code":"LATE",
          "values":{"cliente":{"nome":"Ana"}}}]
        """));

    Map<String, Object> loaded = ((RunEvent.MessageReceived) answers.get(0))
        .values();
    assertEquals(
        Map.of("nome", "Ana", "endereco", Map.of("cidade", "Recife")),
        loaded.get("cliente"));
    assertEquals(List.of(Map.of("sku", "a", "tags", List.of("x"))),
        loaded.get("itens"));
    assertTrue(loaded.containsKey("nada"));
    Map<String, Object> customer = Map.of("cliente", Map.of("nome", "Ana"));
    assertEquals(
        new RunEvent.SignalReceived("w", null, "parada", customer),
        answers.get(1));
    assertEquals(
        new RunEvent.ChildEscalated("sp", null,
            new RunEscalation("LATE", "LATE", customer)),
        answers.get(2));
  }

  @Test
  void refusesAGroupAboveTheSizeLimitInASampleAndInAnAnswer() {
    String rows = "[{\"s1\":\"" + "a".repeat(100 * 1024) + "\"}]";
    JsonNode sample = json("{\"a\":{\"g\":" + rows + "}}");
    JsonNode answer = json("[{\"type\":\"complete\",\"step\":\"a\","
        + "\"values\":{\"g\":" + rows + "}}]");

    for (ProcessError refusal : List.of(
        assertThrows(ProcessError.class,
            () -> SimulationReader.input(sample)),
        assertThrows(ProcessError.class,
            () -> SimulationReader.answers(answer)))) {
      assertEquals(ProcessError.Code.INVALID_INPUT, refusal.code());
      assertTrue(refusal.getMessage().startsWith("O grupo tem dados demais"),
          refusal.getMessage());
    }
  }

  @Test
  void theSizeLimitOfAGroupDoesNotReachAListOfValues() {
    String items = "[\"" + "a".repeat(100 * 1024) + "\"]";

    Map<String, Object> sample = SimulationReader
        .input(json("{\"a\":{\"f\":" + items + "}}")).get("a");

    assertEquals(1, ((List<?>) sample.get("f")).size());
  }

  @Test
  void readsTheStartWithoutATrigger() {
    assertEquals(new StartPoint.Plain("s2"),
        SimulationReader.start(json("{\"nodeId\":\"s2\"}")));
  }

  @Test
  void readsTheEventThatStartsTheProcessWithItsData() {
    StartPoint start = SimulationReader.start(json("""
        {"nodeId":"sm","definitionId":"d1","values":{"numero":42}}"""));

    assertEquals(
        new StartPoint.Triggered("sm", "d1", Map.of("numero", 42)), start);
  }

  @Test
  void theTimeThatStartsTheProcessBringsNoData() {
    assertEquals(new StartPoint.Triggered("st", "d1", Map.of()),
        SimulationReader
            .start(json("{\"nodeId\":\"st\",\"definitionId\":\"d1\"}")));
  }

  @Test
  void withoutAStartNobodyChose() {
    assertEquals(StartPoint.unchosen(), SimulationReader.start(null));
    assertEquals(StartPoint.unchosen(), SimulationReader.start(json("null")));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {"[]|start", "{}|start.nodeId",
      "{\"nodeId\":1}|start.nodeId",
      "{\"nodeId\":\"s\",\"definitionId\":1}|start.definitionId",
      "{\"nodeId\":\"s\",\"values\":{}}|start.definitionId",
      "{\"nodeId\":\"s\",\"definitionId\":\"d\",\"values\":[]}|start.values"})
  void refusesAStartThatIsNotShapedAsExpected(String start, String path) {
    JsonNode sent = json(start);

    ProcessError refusal = assertThrows(ProcessError.class,
        () -> SimulationReader.start(sent));

    assertEquals(ProcessError.Code.INVALID_INPUT, refusal.code());
    assertTrue(refusal.getMessage().endsWith("em " + path + "."),
        refusal.getMessage());
  }

  @Test
  void treatsAMissingOrNullPartAsEmpty() {
    assertTrue(SimulationReader.input(null).isEmpty());
    assertTrue(SimulationReader.input(json("null")).isEmpty());
    assertTrue(SimulationReader.answers(null).isEmpty());
    assertTrue(SimulationReader.answers(json("null")).isEmpty());
    assertTrue(SimulationReader.answers(json("[]")).isEmpty());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "{}|answers",
      "[1]|answers[0]",
      "[{\"step\":\"a\"}]|answers[0].type",
      "[{\"type\":\"cancel\",\"step\":\"a\"}]|answers[0].type",
      "[{\"type\":\"complete\"}]|answers[0].step",
      "[{\"type\":\"complete\",\"step\":1}]|answers[0].step",
      "[{\"type\":\"complete\",\"step\":\"a\",\"token\":7}]|answers[0].token",
      "[{\"type\":\"complete\",\"step\":\"a\",\"note\":[]}]|answers[0].note",
      "[{\"type\":\"complete\",\"step\":\"a\",\"values\":[]}]|answers[0].values",
      "[{\"type\":\"complete\",\"step\":\"a\",\"values\":{\"f\":[[1]]}}]|answers[0].values.f[0]",
      "[{\"type\":\"complete\",\"step\":\"a\",\"values\":{\"f\":[\"a\",null]}}]|answers[0].values.f[1]",
      "[{\"type\":\"complete\",\"step\":\"a\",\"values\":{\"f\":{}}}]|answers[0].values.f",
      "[{\"type\":\"choose\",\"step\":\"a\"}]|answers[0].exits",
      "[{\"type\":\"choose\",\"step\":\"a\",\"exits\":\"sim\"}]|answers[0].exits",
      "[{\"type\":\"choose\",\"step\":\"a\",\"exits\":[\"sim\",2]}]|answers[0].exits[1]",
      "[{\"type\":\"raise\",\"step\":\"a\"}]|answers[0].exception",
      "[{\"type\":\"message\",\"step\":\"a\"},{\"type\":\"x\",\"step\":\"b\"}]|answers[1].type"})
  void refusesAnAnswerThatIsNotShapedAsExpected(String answers, String path) {
    JsonNode sent = json(answers);
    ProcessError refusal = assertThrows(ProcessError.class,
        () -> SimulationReader.answers(sent));

    assertEquals(ProcessError.Code.INVALID_INPUT, refusal.code());
    assertTrue(refusal.getMessage().endsWith("em " + path + "."),
        refusal.getMessage());
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {"[]|input", "{\"a\":1}|input.a",
      "{\"a\":null}|input.a",
      "{\"a\":{\"f\":[{\"x\":{}}]}}|input.a.f[0].x",
      "{\"a\":{\"f\":[{\"x\":[[1]]}]}}|input.a.f[0].x[0]"})
  void refusesSamplesThatAreNotShapedAsExpected(String input, String path) {
    JsonNode sent = json(input);
    ProcessError refusal = assertThrows(ProcessError.class,
        () -> SimulationReader.input(sent));

    assertEquals(ProcessError.Code.INVALID_INPUT, refusal.code());
    assertTrue(refusal.getMessage().endsWith("em " + path + "."),
        refusal.getMessage());
  }

  @Test
  void readsTheReferenceOfAFile() {
    List<RunEvent> answers = SimulationReader.answers(json("""
        [{"type":"complete","step":"a","values":{"f":{"fileId":"f-1",\
        "taskId":"t-1","name":"contrato.pdf",\
        "mediaType":"application/pdf","size":1500}}}]"""));

    assertEquals(List.of(new RunEvent.Complete("a", null, Map.of("f",
        Map.of("fileId", "f-1", "taskId", "t-1", "name", "contrato.pdf",
            "mediaType", "application/pdf", "size", 1500)),
        null)), answers);
  }

  @Test
  void refusesAnObjectThatIsNotTheReferenceOfAFile() {
    JsonNode answers = json("""
        [{"type":"complete","step":"a","values":{"f":{"name":"x.pdf"}}}]""");

    ProcessError refused = assertThrows(ProcessError.class,
        () -> SimulationReader.answers(answers));

    assertTrue(refused.getMessage().contains("answers[0].values.f"));
  }
}
