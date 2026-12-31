package dev.processplatform.inference.langchain4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.processplatform.inference.ScriptedCall;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.ToolResult;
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
 * O contrato contra o formato da Messages API:
 * platform.claude.com/docs/en/build-with-claude/streaming.
 */
class AnthropicTurnInferenceContractTest extends HttpTurnInferenceContract {

  private static final String MODEL = "claude-sonnet-5-6-20260901";

  @Override
  protected InferenceProvider provider() {
    return InferenceProvider.ANTHROPIC;
  }

  @Override
  ProviderSettings settings(URI endpoint) {
    return new ProviderSettings("claude-sonnet-5-6", endpoint, PRICES, "",
        true);
  }

  @Override
  TurnInference adapter(ProviderSettings settings, ProviderKey key) {
    return new AnthropicTurnInference(settings, key);
  }

  @Override
  String modelVersion() {
    return MODEL;
  }

  @Override
  String apiPath() {
    return "/v1/messages";
  }

  @Override
  String sentKey(FakeProvider.Received request) {
    return request.headers().get("x-api-key");
  }

  @Override
  String[] opening() {
    Map<String, Object> usage = Map.of("input_tokens", 500,
        "cache_creation_input_tokens", 100, "cache_read_input_tokens", 400,
        "output_tokens", 1);
    return new String[]{event("message_start",
        Map.of("message",
            Map.of("id", "msg_1", "type", "message", "role", "assistant",
                "model", MODEL, "content", List.of(), "usage", usage)))};
  }

  private static String event(String type, Map<String, ?> data) {
    Map<String, Object> typed = new LinkedHashMap<>(data);
    typed.put("type", type);
    return Sse.event(type, typed);
  }

  private static String blockStart(int index, Map<String, ?> block) {
    return event("content_block_start",
        Map.of("index", index, "content_block", block));
  }

  private static String blockDelta(int index, Map<String, ?> delta) {
    return event("content_block_delta",
        Map.of("index", index, "delta", delta));
  }

  private static String blockStop(int index) {
    return event("content_block_stop", Map.of("index", index));
  }

  @Override
  String[] partialCall(int index, String name, String arguments) {
    return new String[]{
        blockStart(index,
            Map.of("type", "tool_use", "id", "toolu_" + (index + 1), "name",
                name, "input", Map.of())),
        blockDelta(index,
            Map.of("type", "input_json_delta", "partial_json", arguments))};
  }

  @Override
  String[] closeCall(int index, String name, String arguments) {
    return new String[]{blockStop(index)};
  }

  @Override
  String[] cutOffCall(String name, String partialArguments) {
    return Sse.join(partialCall(0, name, partialArguments),
        closeCall(0, name, partialArguments));
  }

  private static String[] stopped(String stopReason) {
    return new String[]{
        event("message_delta",
            Map.of("delta", Map.of("stop_reason", stopReason), "usage",
                Map.of("output_tokens", 50))),
        event("message_stop", Map.of())};
  }

  @Override
  String[] ending(Outcome outcome, List<ScriptedCall> calls) {
    return stopped(switch (outcome) {
      case SUCCESS -> calls.isEmpty() ? "end_turn" : "tool_use";
      case REFUSAL -> "refusal";
      case TRUNCATION -> "max_tokens";
    });
  }

  @Override
  List<String> streamErrors(String message) {
    return List.of(event("error",
        Map.of("error",
            Map.of("type", "overloaded_error", "message", message))));
  }

  @Override
  String[] answerWithoutUsage() {
    return new String[]{
        event("message_start",
            Map.of("message",
                Map.of("id", "msg_1", "type", "message", "role", "assistant",
                    "model", MODEL, "content", List.of()))),
        event("message_delta",
            Map.of("delta", Map.of("stop_reason", "end_turn"))),
        event("message_stop", Map.of())};
  }

  @Override
  String errorBody(String message) {
    return Sse.json(Map.of("type", "error", "error",
        Map.of("type", "api_error", "message", message)));
  }

  private static List<JsonNode> blocks(JsonNode body, String role) {
    List<JsonNode> blocks = new ArrayList<>();
    for (JsonNode message : body.path("messages")) {
      if (message.path("role").asText().equals(role)) {
        message.path("content").forEach(blocks::add);
      }
    }
    return blocks;
  }

  private static List<JsonNode> ofType(List<JsonNode> blocks, String... types) {
    List<String> wanted = List.of(types);
    return blocks.stream()
        .filter(block -> wanted.contains(block.path("type").asText()))
        .toList();
  }

  @Override
  List<String> toolResults(JsonNode body) {
    return ofType(blocks(body, "user"), "tool_result").stream()
        .map(result -> text(result.path("content")))
        .toList();
  }

  private static String text(JsonNode content) {
    if (content.isTextual()) {
      return content.asText();
    }
    StringBuilder text = new StringBuilder();
    content.forEach(part -> text.append(part.path("text").asText()));
    return text.toString();
  }

  @Override
  JsonNode schemaOf(JsonNode tool) {
    return tool.path("input_schema");
  }

  @Test
  void sendsTheOutputLimitTheApiVersionAndTheInstructionsAsSystem() {
    FakeProvider fake = fake(
        request -> FakeProvider.events(answer(List.of())));

    events(at(fake.endpoint(), new CountingKey()), firstRequest());

    FakeProvider.Received sent = fake.received().getFirst();
    JsonNode body = Sse.parse(sent.body());
    assertTrue(!sent.headers().getOrDefault("anthropic-version", "").isBlank());
    assertEquals(1000, body.path("max_tokens").asInt());
    assertTrue(body.path("stream").asBoolean(), sent.body());
    assertTrue(body.path("system").toString().contains(REQUEST_MARKER),
        sent.body());
    assertTrue(body.path("thinking").isMissingNode(), sent.body());
  }

  @Test
  void cachesTheSystemTheToolsAndTheConversation() {
    JsonNode body = sentFor(firstRequest(), settings -> settings);
    JsonNode tools = body.path("tools");

    assertTrue(body.path("system").get(0).has("cache_control"),
        body.toString());
    assertTrue(tools.get(tools.size() - 1).has("cache_control"),
        body.toString());
    assertTrue(body.has("cache_control"), body.toString());
  }

  @Test
  void marksARefusedResultAsAnError() {
    PastTurn turn = new PastTurn(List.of(new ToolExchange(
        new ToolCall("call_a", "read_step", Map.of("id", "a")),
        ToolResult.refused("sem-acesso"))));

    JsonNode body = sentFor(requestAfter(List.of(turn)), settings -> settings);

    assertTrue(ofType(blocks(body, "user"), "tool_result").getFirst()
        .path("is_error")
        .asBoolean(), body.toString());
  }

  @Test
  void reportsAFullContextWindowAsTruncated() {
    TurnInference inference = against(request -> FakeProvider.events(
        Sse.join(opening(), stopped("model_context_window_exceeded"))));

    assertEquals(TurnStatus.TRUNCATED,
        endOf(events(inference, firstRequest())).status());
  }

  private String[] thoughtThenCall() {
    return Sse.join(opening(), new String[]{
        blockStart(0,
            Map.of("type", "thinking", "thinking", "", "signature", "")),
        blockDelta(0,
            Map.of("type", "thinking_delta", "thinking", "vou criar")),
        blockDelta(0,
            Map.of("type", "signature_delta", "signature", "assinatura-1")),
        blockStop(0),
        blockStart(1,
            Map.of("type", "thinking", "thinking", "", "signature", "")),
        blockDelta(1,
            Map.of("type", "signature_delta", "signature", "assinatura-2")),
        blockStop(1),
        blockStart(2,
            Map.of("type", "redacted_thinking", "data", "cifrado-3")),
        blockStop(2)},
        whole(3, STEP), ending(Outcome.SUCCESS, List.of(STEP)));
  }

  @Test
  void returnsEveryThinkingBlockExactlyOnTheNextTurn() {
    FakeProvider fake = fake(request -> FakeProvider.events(
        toolResults(Sse.parse(request.body())).isEmpty()
            ? thoughtThenCall()
            : answer(List.of())));
    TurnInference inference = at(fake.endpoint(), new CountingKey());
    TurnContinuation continuation = continuationOf(inference);

    events(inference,
        requestAfter(List.of(pastStep("toolu_4", continuation))));

    List<JsonNode> sent = ofType(
        blocks(Sse.parse(fake.received().get(1).body()), "assistant"),
        "thinking", "redacted_thinking");
    assertEquals(3, sent.size(), fake.received().get(1).body());
    assertEquals("vou criar", sent.get(0).path("thinking").asText());
    assertEquals("assinatura-1", sent.get(0).path("signature").asText());
    assertEquals("thinking", sent.get(1).path("type").asText());
    assertEquals("", sent.get(1).path("thinking").asText("ausente"));
    assertEquals("assinatura-2", sent.get(1).path("signature").asText());
    assertEquals("redacted_thinking", sent.get(2).path("type").asText());
    assertEquals("cifrado-3", sent.get(2).path("data").asText());
  }

  @Test
  void rebuildsTheHistoryWithoutAContinuationWithNoThinkingBlock() {
    JsonNode body = sentFor(
        requestAfter(List.of(pastStep("call_a", null),
            pastStep("call_b", null))),
        settings -> settings);

    List<JsonNode> calls = ofType(blocks(body, "assistant"), "tool_use");
    List<JsonNode> results = ofType(blocks(body, "user"), "tool_result");
    assertEquals(2, calls.size(), body.toString());
    assertEquals("call_a", calls.get(0).path("id").asText());
    assertEquals("call_b", calls.get(1).path("id").asText());
    assertEquals("call_a", results.get(0).path("tool_use_id").asText());
    assertEquals("call_b", results.get(1).path("tool_use_id").asText());
    assertTrue(ofType(blocks(body, "assistant"), "thinking",
        "redacted_thinking").isEmpty(), body.toString());
  }
}
