package dev.processplatform.inference.langchain4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.processplatform.inference.ScriptedCall;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnContinuation;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * O contrato contra os eventos da Responses API:
 * developers.openai.com/api/reference/resources/responses/streaming-events.
 */
class OpenAiTurnInferenceContractTest extends HttpTurnInferenceContract {

  private static final String MODEL = "gpt-6.2-sol-2026-09-01";
  private static final String ENCRYPTED = "raciocinio-cifrado-77";

  @Override
  protected InferenceProvider provider() {
    return InferenceProvider.OPENAI;
  }

  @Override
  ProviderSettings settings(URI endpoint) {
    return new ProviderSettings("gpt-6.2-sol", endpoint, PRICES, "medium",
        true);
  }

  @Override
  TurnInference adapter(ProviderSettings settings, ProviderKey key) {
    return new OpenAiTurnInference(settings, key);
  }

  @Override
  String modelVersion() {
    return MODEL;
  }

  @Override
  String apiPath() {
    return "/v1/responses";
  }

  @Override
  String sentKey(FakeProvider.Received request) {
    return request.headers().get("Authorization").replaceFirst("^Bearer ", "");
  }

  private static String event(String type, Map<String, ?> data) {
    Map<String, Object> typed = new LinkedHashMap<>(data);
    typed.put("type", type);
    return Sse.event(type, typed);
  }

  private static Map<String, Object> response(String status,
      List<Map<String, Object>> output) {
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("id", "resp_1");
    response.put("model", MODEL);
    response.put("status", status);
    response.put("output", output);
    response.put("usage", Map.of("input_tokens", 1000, "input_tokens_details",
        Map.of("cached_tokens", 400, "cache_write_tokens", 100),
        "output_tokens", 50, "output_tokens_details",
        Map.of("reasoning_tokens", 10), "total_tokens", 1050));
    return response;
  }

  @Override
  String[] opening() {
    return new String[]{event("response.created",
        Map.of("response", Map.of("id", "resp_1", "model", MODEL, "status",
            "in_progress", "output", List.of())))};
  }

  private static Map<String, Object> functionCall(int index, String name,
      String arguments) {
    return Map.of("type", "function_call", "id", "fc_" + (index + 1),
        "call_id", "call_" + (index + 1), "name", name, "arguments",
        arguments);
  }

  @Override
  String[] partialCall(int index, String name, String arguments) {
    return new String[]{
        event("response.output_item.added",
            Map.of("output_index", index, "item",
                functionCall(index, name, ""))),
        event("response.function_call_arguments.delta",
            Map.of("item_id", "fc_" + (index + 1), "output_index", index,
                "delta", arguments))};
  }

  @Override
  String[] closeCall(int index, String name, String arguments) {
    return new String[]{
        event("response.function_call_arguments.done",
            Map.of("item_id", "fc_" + (index + 1), "output_index", index,
                "arguments", arguments)),
        event("response.output_item.done",
            Map.of("output_index", index, "item",
                functionCall(index, name, arguments)))};
  }

  @Override
  String[] cutOffCall(String name, String partialArguments) {
    return partialCall(0, name, partialArguments);
  }

  private static List<Map<String, Object>> items(List<ScriptedCall> calls) {
    List<Map<String, Object>> items = new ArrayList<>();
    for (int index = 0; index < calls.size(); index++) {
      items.add(functionCall(index, calls.get(index).name(),
          Sse.json(calls.get(index).arguments())));
    }
    return items;
  }

  @Override
  String[] ending(Outcome outcome, List<ScriptedCall> calls) {
    return switch (outcome) {
      case SUCCESS -> completed(items(calls));
      case REFUSAL -> refused();
      case TRUNCATION -> incomplete("max_output_tokens");
    };
  }

  private static String[] completed(List<Map<String, Object>> output) {
    return new String[]{event("response.completed",
        Map.of("response", response("completed", output)))};
  }

  private static String[] incomplete(String reason) {
    Map<String, Object> response = response("incomplete", List.of());
    response.put("incomplete_details", Map.of("reason", reason));
    return new String[]{
        event("response.incomplete", Map.of("response", response))};
  }

  private static String[] refused() {
    Map<String, Object> message = Map.of("type", "message", "id", "msg_1",
        "role", "assistant", "status", "completed", "content",
        List.of(Map.of("type", "refusal", "refusal", "não posso")));
    return Sse.join(new String[]{
        event("response.refusal.delta",
            Map.of("item_id", "msg_1", "delta", "não posso")),
        event("response.refusal.done",
            Map.of("item_id", "msg_1", "refusal", "não posso"))},
        completed(List.of(message)));
  }

  @Override
  List<String> streamErrors(String message) {
    Map<String, Object> failed = response("failed", List.of());
    failed.put("error", Map.of("code", "server_error", "message", message));
    return List.of(event("response.failed", Map.of("response", failed)),
        event("error", Map.of("code", "server_error", "message", message)));
  }

  @Override
  String[] answerWithoutUsage() {
    Map<String, Object> response = response("completed", List.of());
    response.remove("usage");
    return Sse.join(opening(), new String[]{
        event("response.completed", Map.of("response", response))});
  }

  @Override
  String errorBody(String message) {
    return Sse.json(Map.of("error",
        Map.of("type", "server_error", "code", "x", "message", message)));
  }

  private static List<JsonNode> inputOfType(JsonNode body, String type) {
    List<JsonNode> items = new ArrayList<>();
    for (JsonNode item : body.path("input")) {
      if (item.path("type").asText().equals(type)) {
        items.add(item);
      }
    }
    return items;
  }

  @Override
  List<String> toolResults(JsonNode body) {
    return inputOfType(body, "function_call_output").stream()
        .map(item -> item.path("output").asText())
        .toList();
  }

  @Override
  JsonNode schemaOf(JsonNode tool) {
    return tool.path("parameters");
  }

  @Test
  void asksForAnUnstoredStreamWithTheEncryptedReasoning() {
    JsonNode body = sentFor(firstRequest(), settings -> settings);

    assertTrue(body.path("stream").asBoolean(), body.toString());
    assertTrue(body.has("store"), body.toString());
    assertTrue(!body.path("store").asBoolean(true), body.toString());
    assertEquals("medium", body.path("reasoning").path("effort").asText());
    assertTrue(body.path("parallel_tool_calls").asBoolean(), body.toString());
    assertEquals(1000, body.path("max_output_tokens").asInt());
    assertTrue(body.path("include")
        .toString()
        .contains("reasoning.encrypted_content"), body.toString());
  }

  @Test
  void reportsAFilteredAnswerAsRefused() {
    TurnInference inference = against(request -> FakeProvider.events(
        Sse.join(opening(), incomplete("content_filter"))));

    assertEquals(TurnStatus.REFUSED,
        endOf(events(inference, firstRequest())).status());
  }

  private static String failed(String code, Map<String, Object> usage,
      List<Map<String, Object>> output) {
    Map<String, Object> response = response("failed", output);
    response.put("usage", usage);
    response.put("error",
        Map.of("code", code, "message", "sem crédito " + ANSWER_MARKER));
    return event("response.failed", Map.of("response", response));
  }

  private static String refusedFor(String code) {
    return failed(code, null, List.of());
  }

  private void assertUnbilledRefusal(FakeProvider.Script script,
      String reason) {
    try (CapturedLog log = new CapturedLog()) {
      TurnEnded end = endOf(
          events(against(request -> script), firstRequest()));

      assertEquals(TurnStatus.MISCONFIGURED, end.status(), reason);
      assertEquals(InferenceUsage.NONE, end.usage(), reason);
      assertWarned(log, "status=MISCONFIGURED", "cause=" + reason);
      assertNoLeak(log.text());
    }
  }

  private void assertNoEnd(String reason, String... sent) {
    try (CapturedLog log = new CapturedLog()) {
      List<InferenceEvent> events = events(
          against(request -> FakeProvider.events(sent)), firstRequest());

      assertFalse(hasEnd(events), events.toString());
      assertWarned(log, "status=UNKNOWN", "cause=" + reason);
      assertNoLeak(log.text());
    }
  }

  private static void assertWarned(CapturedLog log, String status,
      String cause) {
    assertTrue(log.warnings()
        .stream()
        .anyMatch(line -> line.contains(status) && line.contains(cause)),
        log.warnings().toString());
  }

  @Test
  void reportsABillingRefusalSentInTheStreamAsMisconfigured() {
    for (String code : List.of("credit_balance_exhausted",
        "organization_spend_limit_exceeded", "project_spend_limit_exceeded",
        "api_key_spend_limit_exceeded", "organization_usage_limit_exceeded",
        "billing_not_active", "insufficient_quota")) {
      assertUnbilledRefusal(FakeProvider.events(
          Sse.join(opening(), new String[]{refusedFor(code)})), code);
    }
  }

  @Test
  void reportsABillingRefusalSentAsAnErrorEvent() {
    String error = event("error", Map.of("code", "credit_balance_exhausted",
        "message", ANSWER_MARKER));

    assertUnbilledRefusal(FakeProvider.events(error),
        "credit_balance_exhausted");
  }

  @Test
  void reportsABillingRefusalAnsweredWith429AsMisconfigured() {
    String body = Sse.json(Map.of("error",
        Map.of("type", "insufficient_quota", "code",
            "credit_balance_exhausted", "message", ANSWER_MARKER)));

    assertUnbilledRefusal(FakeProvider.status(429, body),
        "credit_balance_exhausted");
  }

  @Test
  void endsWithoutAnEndWhenTheBillingRefusalComesAfterOutput() {
    assertNoEnd("credit_balance_exhausted", Sse.join(opening(),
        whole(0, STEP), new String[]{refusedFor("credit_balance_exhausted")}));
  }

  @Test
  void endsWithoutAnEndWhenTheBillingRefusalShowsConsumption() {
    String consumed = failed("credit_balance_exhausted",
        Map.of("input_tokens", 1000, "output_tokens", 0, "total_tokens", 1000),
        List.of());
    String unreadable = failed("credit_balance_exhausted",
        Map.of("input_tokens", 1000), List.of());
    String withOutput = failed("credit_balance_exhausted", null,
        List.of(functionCall(0, "add_step", "{}")));

    for (String refusal : List.of(consumed, unreadable, withOutput)) {
      assertNoEnd("credit_balance_exhausted",
          Sse.join(opening(), new String[]{refusal}));
    }
  }

  @Test
  void logsAStreamFailureByAKnownReasonOnly() {
    assertNoEnd("server_error",
        Sse.join(opening(), new String[]{refusedFor("server_error")}));
    assertNoEnd("other",
        Sse.join(opening(), new String[]{refusedFor(ANSWER_MARKER)}));
  }

  private String[] reasonedThenCall() {
    Map<String, Object> reasoning = Map.of("type", "reasoning", "id", "rs_1",
        "summary", List.of(), "encrypted_content", ENCRYPTED);
    List<Map<String, Object>> output = new ArrayList<>(List.of(reasoning));
    output.addAll(items(List.of(STEP)));
    return Sse.join(opening(), new String[]{
        event("response.output_item.done",
            Map.of("output_index", 0, "item", reasoning))},
        whole(0, STEP), completed(output));
  }

  @Test
  void returnsTheEncryptedReasoningBeforeItsCallOnTheNextTurn() {
    FakeProvider fake = fake(request -> FakeProvider.events(
        toolResults(Sse.parse(request.body())).isEmpty()
            ? reasonedThenCall()
            : answer(List.of())));
    TurnInference inference = at(fake.endpoint(), new CountingKey());
    TurnContinuation continuation = continuationOf(inference);

    events(inference,
        requestAfter(List.of(pastStep("call_1", continuation))));

    List<String> types = new ArrayList<>();
    Sse.parse(fake.received().get(1).body())
        .path("input")
        .forEach(item -> types.add(item.path("type").asText()));
    JsonNode sent = inputOfType(Sse.parse(fake.received().get(1).body()),
        "reasoning").getFirst();
    assertEquals(ENCRYPTED, sent.path("encrypted_content").asText());
    assertTrue(types.indexOf("reasoning") < types.indexOf("function_call"),
        types.toString());
  }

  @Test
  void rebuildsTheHistoryWithoutAContinuationWithNoReasoningItem() {
    JsonNode body = sentFor(
        requestAfter(List.of(pastStep("call_a", null),
            pastStep("call_b", null))),
        settings -> settings);

    List<JsonNode> calls = inputOfType(body, "function_call");
    List<JsonNode> results = inputOfType(body, "function_call_output");
    assertEquals(2, calls.size(), body.toString());
    assertEquals("call_a", calls.get(0).path("call_id").asText());
    assertEquals("call_b", calls.get(1).path("call_id").asText());
    assertEquals("call_a", results.get(0).path("call_id").asText());
    assertEquals("call_b", results.get(1).path("call_id").asText());
    assertTrue(inputOfType(body, "reasoning").isEmpty(), body.toString());
  }
}
