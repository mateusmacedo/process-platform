package dev.processplatform.inference.langchain4j;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.data.message.AiMessage;
import dev.processplatform.inference.ScriptedCall;
import dev.processplatform.inference.TurnInferenceByProvider;
import dev.processplatform.inference.TurnInferenceContract;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.ToolRequested;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.OutputShape;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.ToolKind;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.TurnContinuation;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.helpers.test.AssertSubscriber;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * O contrato da porta mais os casos de transporte, contra um fornecedor de
 * mentira. A subclasse só diz como o fornecedor dela fala.
 */
abstract class HttpTurnInferenceContract extends TurnInferenceContract {

  enum Outcome {
    SUCCESS,
    REFUSAL,
    TRUNCATION
  }

  static final String ANSWER_MARKER = "marcador-da-resposta-9001";
  static final String REQUEST_MARKER = "marcador-do-pedido-3033";

  static final TokenPrices PRICES = new TokenPrices(2_000_000, 2_500_000,
      100_000, 10_000_000);

  static final ScriptedCall STEP = new ScriptedCall("add_step",
      Map.of("id", "b"));

  private static final Duration PATIENCE = Duration.ofSeconds(10);
  private static final long CLOSE_DEADLINE = 2000;
  private static final long PAUSE_MILLIS = 300;

  private final List<AutoCloseable> opened = new ArrayList<>();

  abstract ProviderSettings settings(URI endpoint);

  abstract TurnInference adapter(ProviderSettings settings, ProviderKey key);

  abstract String modelVersion();

  abstract String apiPath();

  abstract String sentKey(FakeProvider.Received request);

  abstract String[] opening();

  /** Os eventos de uma chamada até o último pedaço dos argumentos. */
  abstract String[] partialCall(int index, String name, String arguments);

  /** Os eventos que fecham a chamada começada por {@link #partialCall}. */
  abstract String[] closeCall(int index, String name, String arguments);

  abstract String[] ending(Outcome outcome, List<ScriptedCall> calls);

  /** O que o fornecedor manda de uma chamada que o limite de tokens cortou. */
  abstract String[] cutOffCall(String name, String partialArguments);

  /** As formas documentadas de o fluxo avisar um erro depois de começar. */
  abstract List<String> streamErrors(String message);

  abstract String errorBody(String message);

  /** Uma resposta completa, sem ferramenta e sem dizer o consumo. */
  abstract String[] answerWithoutUsage();

  /** O texto de cada resultado de ferramenta que o pedido leva. */
  abstract List<String> toolResults(JsonNode body);

  /** O esquema e a marca de estrita de cada ferramenta do pedido. */
  abstract JsonNode schemaOf(JsonNode tool);

  @AfterEach
  void closeFakes() throws Exception {
    for (AutoCloseable fake : opened) {
      fake.close();
    }
  }

  @Override
  protected TurnInference calling(List<ScriptedCall> calls) {
    return against(request -> FakeProvider.events(answer(calls)));
  }

  @Override
  protected TurnInference ending(TurnStatus status) {
    return against(request -> switch (status) {
      case COMPLETED -> FakeProvider.events(answer(List.of()));
      case REFUSED -> FakeProvider
          .events(finished(Outcome.REFUSAL, List.of()));
      case TRUNCATED -> FakeProvider
          .events(finished(Outcome.TRUNCATION, List.of()));
      case OUT_OF_SHAPE -> FakeProvider.events(outOfShape());
      case LIMITED -> failing(429);
      case UNAVAILABLE -> failing(503);
      case MISCONFIGURED -> failing(401);
    });
  }

  @Override
  protected TurnInference callingAfterReading(String expected,
      ScriptedCall call) {
    return against(request -> {
      boolean read = toolResults(Sse.parse(request.body())).stream()
          .anyMatch(result -> result.contains(expected));
      return FakeProvider.events(answer(read ? List.of(call) : List.of()));
    });
  }

  @Override
  protected TurnInference pausingAfter(ScriptedCall call) {
    List<ScriptedCall> calls = List.of(call);
    return against(request -> FakeProvider.paused(
        Sse.join(opening(), whole(0, call)), new CountDownLatch(1),
        PAUSE_MILLIS, ending(Outcome.SUCCESS, calls)));
  }

  final FakeProvider fake(
      Function<FakeProvider.Received, FakeProvider.Script> responder) {
    FakeProvider fake = new FakeProvider(responder);
    opened.add(fake);
    return fake;
  }

  private RawProvider raw(RawProvider.Ending ending, String... events) {
    RawProvider raw = new RawProvider(ending, events);
    opened.add(raw);
    return raw;
  }

  final TurnInference against(
      Function<FakeProvider.Received, FakeProvider.Script> responder) {
    return at(fake(responder).endpoint(), new CountingKey());
  }

  final TurnInference at(URI endpoint, ProviderKey key) {
    return adapter(settings(endpoint), key);
  }

  final String[] whole(int index, ScriptedCall call) {
    String arguments = Sse.json(call.arguments());
    return Sse.join(partialCall(index, call.name(), arguments),
        closeCall(index, call.name(), arguments));
  }

  final String[] answer(List<ScriptedCall> calls) {
    return finished(Outcome.SUCCESS, calls);
  }

  private String[] finished(Outcome outcome, List<ScriptedCall> calls) {
    String[] events = opening();
    for (int index = 0; index < calls.size(); index++) {
      events = Sse.join(events, whole(index, calls.get(index)));
    }
    return Sse.join(events, ending(outcome, calls));
  }

  private String[] outOfShape() {
    return Sse.join(opening(), partialCall(0, "add_step", "[1,2]"),
        closeCall(0, "add_step", "[1,2]"),
        ending(Outcome.SUCCESS, List.of()));
  }

  private FakeProvider.Script failing(int status) {
    return FakeProvider.status(status, errorBody(
        "recusado " + CountingKey.MARKER + " " + REQUEST_MARKER));
  }

  private TurnRequest requestWith(List<PastTurn> history,
      List<ToolDefinition> tools) {
    return new TurnRequest(provider(),
        "Monte o processo pedido. " + REQUEST_MARKER,
        Map.of("text", "a pessoa pede " + REQUEST_MARKER), tools, history, 1000,
        PATIENCE);
  }

  final TurnRequest firstRequest() {
    return requestWith(List.of(), tools());
  }

  final TurnRequest requestAfter(List<PastTurn> history) {
    return requestWith(history, tools());
  }

  static List<ToolDefinition> tools() {
    return List.of(tool("read_step", ToolKind.READ),
        tool("add_step", ToolKind.PART));
  }

  private static ToolDefinition tool(String name, ToolKind kind) {
    Map<String, OutputShape> properties = new LinkedHashMap<>();
    properties.put("id", new OutputShape.Text("o identificador"));
    properties.put("kind",
        new OutputShape.Choice("o tipo", List.of("", "human")));
    properties.put("required", new OutputShape.Flag("se é obrigatório"));
    properties.put("fields", new OutputShape.ListOf("os campos",
        new OutputShape.ObjectOf("um campo",
            Map.of("label", new OutputShape.Text("o rótulo")))));
    return new ToolDefinition(name, "ferramenta " + name, kind,
        new OutputShape.ObjectOf("argumentos", properties));
  }

  static List<InferenceEvent> events(TurnInference inference,
      TurnRequest request) {
    return inference.turn(request).collect().asList().await().atMost(PATIENCE);
  }

  static TurnEnded endOf(List<InferenceEvent> events) {
    assertFalse(events.isEmpty(), "a volta saiu vazia");
    return assertInstanceOf(TurnEnded.class, events.getLast());
  }

  static boolean hasEnd(List<InferenceEvent> events) {
    return events.stream().anyMatch(TurnEnded.class::isInstance);
  }

  static boolean hasCall(List<InferenceEvent> events) {
    return events.stream().anyMatch(ToolRequested.class::isInstance);
  }

  private static AssertSubscriber<InferenceEvent> follow(
      TurnInference inference, TurnRequest request) {
    return inference.turn(request)
        .subscribe()
        .withSubscriber(AssertSubscriber.create(Long.MAX_VALUE));
  }

  private static void settle() {
    Uni.createFrom()
        .voidItem()
        .onItem()
        .delayIt()
        .by(Duration.ofMillis(500))
        .await()
        .atMost(PATIENCE);
  }

  private static JsonNode sentBody(FakeProvider fake, int index) {
    return Sse.parse(fake.received().get(index).body());
  }

  @Test
  void deliversACallBeforeTheAnswerEnds() {
    CountDownLatch resume = new CountDownLatch(1);
    String[] first = Sse.join(opening(), whole(0, STEP),
        partialCall(1, "read_step", "{\"id\":\"c\"}"));
    String[] rest = Sse.join(closeCall(1, "read_step", "{\"id\":\"c\"}"),
        ending(Outcome.SUCCESS,
            List.of(STEP, new ScriptedCall("read_step", Map.of("id", "c")))));
    TurnInference inference = against(
        request -> FakeProvider.paused(first, resume, 5000, rest));

    AssertSubscriber<InferenceEvent> turn = follow(inference, firstRequest());
    turn.awaitNextItem(Duration.ofSeconds(3));
    List<InferenceEvent> early = List.copyOf(turn.getItems());
    resume.countDown();
    turn.awaitCompletion(PATIENCE);

    assertEquals(1, early.size(), early.toString());
    assertInstanceOf(ToolRequested.class, early.getFirst());
    assertEquals(3, turn.getItems().size(), turn.getItems().toString());
  }

  @Test
  void endsWithoutATurnEndWhenTheConnectionDropsMidStream() throws Exception {
    RawProvider raw = raw(RawProvider.Ending.DROP,
        Sse.join(opening(), whole(0, STEP)));

    List<InferenceEvent> events = events(at(raw.endpoint(), new CountingKey()),
        firstRequest());

    assertEquals(1, raw.requests());
    assertEquals(1, events.size(), events.toString());
    assertInstanceOf(ToolRequested.class, events.getFirst());
  }

  @Test
  void endsWithoutATurnEndWhenTheStreamStopsBeforeItsFinalEvent() {
    FakeProvider fake = fake(request -> FakeProvider
        .events(Sse.join(opening(), whole(0, STEP))));

    List<InferenceEvent> events = events(
        at(fake.endpoint(), new CountingKey()), firstRequest());

    assertEquals(1, fake.received().size());
    assertFalse(hasEnd(events), events.toString());
  }

  @Test
  void endsWithoutATurnEndOnAnErrorSentAfterTheStreamStarted() {
    for (String error : streamErrors("falhou")) {
      FakeProvider fake = fake(request -> FakeProvider.events(
          Sse.join(opening(), whole(0, STEP), new String[]{error})));

      List<InferenceEvent> events = events(
          at(fake.endpoint(), new CountingKey()), firstRequest());

      assertEquals(1, fake.received().size(), error);
      assertFalse(hasEnd(events), error + events);
    }
  }

  @Test
  void closesTheConnectionWhenCancelledBeforeTheResponse() throws Exception {
    RawProvider raw = raw(RawProvider.Ending.HOLD);
    AssertSubscriber<InferenceEvent> turn = follow(
        at(raw.endpoint(), new CountingKey()), firstRequest());
    assertTrue(raw.awaitRequest(5000), "o pedido não chegou");

    turn.cancel();

    assertTrue(raw.awaitCloseByClient(CLOSE_DEADLINE), "conexão aberta");
    assertFalse(hasEnd(turn.getItems()), turn.getItems().toString());
  }

  @Test
  void closesTheConnectionWhenCancelledMidResponse() throws Exception {
    RawProvider raw = raw(RawProvider.Ending.HOLD,
        Sse.join(opening(), whole(0, STEP)));
    AssertSubscriber<InferenceEvent> turn = follow(
        at(raw.endpoint(), new CountingKey()), firstRequest());
    turn.awaitNextItem(Duration.ofSeconds(3));

    turn.cancel();

    assertTrue(raw.awaitCloseByClient(CLOSE_DEADLINE), "conexão aberta");
    assertFalse(hasEnd(turn.getItems()), turn.getItems().toString());
  }

  @Test
  void closesTheConnectionAndGivesNoEndAtTheTimeout() throws Exception {
    RawProvider raw = raw(RawProvider.Ending.HOLD,
        Sse.join(opening(), whole(0, STEP)));
    TurnInference router = new TurnInferenceByProvider(
        Map.of(provider(), at(raw.endpoint(), new CountingKey())));
    TurnRequest base = firstRequest();
    TurnRequest shortTurn = new TurnRequest(base.provider(),
        base.instructions(),
        base.input(), base.tools(), base.history(), base.maxOutputTokens(),
        Duration.ofSeconds(1));

    List<InferenceEvent> events = events(router, shortTurn);

    assertEquals(1, raw.requests());
    assertFalse(hasEnd(events), events.toString());
    assertTrue(raw.awaitCloseByClient(CLOSE_DEADLINE), "conexão aberta");
  }

  private void assertOneRequestFor(int status, TurnStatus expected) {
    FakeProvider fake = fake(request -> failing(status));

    TurnEnded end = endOf(events(at(fake.endpoint(), new CountingKey()),
        firstRequest()));
    settle();

    assertEquals(expected, end.status());
    assertEquals(InferenceUsage.NONE, end.usage());
    assertEquals(Duration.ZERO, end.retryAfter());
    assertEquals(1, fake.received().size());
  }

  @Test
  void doesNotRetryARateLimit() {
    assertOneRequestFor(429, TurnStatus.LIMITED);
  }

  @Test
  void doesNotRetryAServerError() {
    assertOneRequestFor(500, TurnStatus.UNAVAILABLE);
  }

  @Test
  void reportsAnOverloadedProviderAsUnavailable() {
    assertOneRequestFor(529, TurnStatus.UNAVAILABLE);
  }

  @Test
  void reportsTheRejectedRequestStatusesAsMisconfigured() {
    for (int status : new int[]{400, 402, 403, 404}) {
      assertOneRequestFor(status, TurnStatus.MISCONFIGURED);
    }
  }

  @Test
  void doesNotRetryAConnectionCutBeforeTheAnswer() {
    RawProvider raw = raw(RawProvider.Ending.DROP);

    List<InferenceEvent> events = events(at(raw.endpoint(), new CountingKey()),
        firstRequest());
    settle();

    assertEquals(1, raw.requests());
    assertFalse(hasEnd(events), events.toString());
  }

  @Test
  void reportsARefusedConnectionAsUnavailable() {
    int port;
    try (ServerSocket free = new ServerSocket(0, 1,
        InetAddress.getByName("localhost"))) {
      port = free.getLocalPort();
    } catch (IOException cause) {
      throw new UncheckedIOException(cause);
    }

    TurnEnded end = endOf(events(
        at(URI.create("http://localhost:" + port + "/v1"), new CountingKey()),
        firstRequest()));

    assertEquals(TurnStatus.UNAVAILABLE, end.status());
    assertEquals(InferenceUsage.NONE, end.usage());
  }

  @Test
  void invalidatesTheKeyWhenTheProviderRejectsIt() {
    FakeProvider fake = fake(request -> failing(401));
    CountingKey key = new CountingKey();

    events(at(fake.endpoint(), key), firstRequest());

    assertEquals(1, key.invalidations());
  }

  @Test
  void keepsTheKeyOnAFailureThatIsNotAboutIt() {
    FakeProvider fake = fake(request -> failing(429));
    CountingKey key = new CountingKey();

    TurnEnded end = endOf(events(at(fake.endpoint(), key), firstRequest()));

    assertEquals(TurnStatus.LIMITED, end.status());
    assertEquals(0, key.invalidations());
  }

  @Test
  void reportsAnUnreadableKeyAsMisconfiguredWithoutCalling() {
    assertMisconfiguredWithoutCalling(new CountingKey(
        () -> Uni.createFrom().failure(new IllegalStateException("negado"))));
  }

  @Test
  void reportsAnEmptyKeyAsMisconfiguredWithoutCalling() {
    assertMisconfiguredWithoutCalling(
        new CountingKey(() -> Uni.createFrom().item("")));
  }

  private void assertMisconfiguredWithoutCalling(ProviderKey key) {
    FakeProvider fake = fake(
        request -> FakeProvider.events(answer(List.of())));

    TurnEnded end = endOf(events(at(fake.endpoint(), key), firstRequest()));

    assertEquals(TurnStatus.MISCONFIGURED, end.status());
    assertEquals(InferenceUsage.NONE, end.usage());
    assertEquals(0, fake.received().size());
  }

  @Test
  void sendsTheRotatedKeyOnTheNextTurn() {
    FakeProvider fake = fake(
        request -> FakeProvider.events(answer(List.of())));
    CountingKey key = new CountingKey();
    TurnInference inference = at(fake.endpoint(), key);
    events(inference, firstRequest());

    key.rotateTo("chave-nova");
    events(inference, firstRequest());

    assertEquals(CountingKey.MARKER, sentKey(fake.received().get(0)));
    assertEquals("chave-nova", sentKey(fake.received().get(1)));
  }

  @Test
  void postsToTheApiOfTheProviderWithTheKeyAndTheModel() {
    FakeProvider fake = fake(
        request -> FakeProvider.events(answer(List.of())));

    events(at(fake.endpoint(), new CountingKey()), firstRequest());

    FakeProvider.Received sent = fake.received().getFirst();
    assertEquals("POST", sent.method());
    assertEquals(apiPath(), sent.path());
    assertEquals(CountingKey.MARKER, sentKey(sent));
    assertTrue(sent.body().contains(REQUEST_MARKER), sent.body());
  }

  @Test
  void sendsNoTemperatureNorIdentifierOfAnyone() {
    JsonNode body = sentFor(firstRequest(), settings -> settings);

    assertTrue(body.path("temperature").isMissingNode(), body.toString());
    assertTrue(body.path("user").isMissingNode(), body.toString());
    assertTrue(body.path("safety_identifier").isMissingNode(), body.toString());
    assertTrue(body.path("metadata").isMissingNode(), body.toString());
    assertTrue(body.path("previous_response_id").isMissingNode(),
        body.toString());
  }

  @Test
  void sendsEveryToolAsStrictWithAllFieldsRequired() {
    JsonNode tools = sentFor(firstRequest(), settings -> settings)
        .path("tools");

    assertEquals(2, tools.size(), tools.toString());
    for (JsonNode tool : tools) {
      assertTrue(tool.path("strict").asBoolean(), tool.toString());
      JsonNode schema = schemaOf(tool);
      assertClosed(schema, "id", "kind", "required", "fields");
      assertClosed(schema.path("properties").path("fields").path("items"),
          "label");
    }
  }

  @Test
  void mapsEachShapeToItsSchemaType() {
    JsonNode properties = schemaOf(
        sentFor(firstRequest(), settings -> settings).path("tools").get(0))
        .path("properties");

    assertEquals("string", properties.path("id").path("type").asText());
    assertEquals("[\"\",\"human\"]",
        properties.path("kind").path("enum").toString());
    assertEquals("boolean",
        properties.path("required").path("type").asText());
    assertEquals("array", properties.path("fields").path("type").asText());
  }

  @Test
  void marksAtMostTwentyToolsAsStrictPartsFirst() {
    List<ToolDefinition> many = new ArrayList<>();
    IntStream.range(0, 5)
        .forEach(i -> many.add(tool("read_" + i, ToolKind.READ)));
    IntStream.range(0, 18)
        .forEach(i -> many.add(tool("part_" + i, ToolKind.PART)));

    JsonNode tools = sentFor(requestWith(List.of(), many),
        settings -> settings).path("tools");

    assertEquals(23, tools.size());
    int strict = 0;
    int strictParts = 0;
    for (JsonNode tool : tools) {
      if (tool.path("strict").asBoolean()) {
        strict++;
        strictParts += tool.path("name").asText().startsWith("part_") ? 1 : 0;
      }
    }
    assertEquals(20, strict);
    assertEquals(18, strictParts);
  }

  @Test
  void marksNoToolAsStrictWhenTheSettingIsOff() {
    JsonNode tools = sentFor(firstRequest(),
        settings -> settings.withStrictTools(false)).path("tools");

    assertEquals(2, tools.size(), tools.toString());
    for (JsonNode tool : tools) {
      assertFalse(tool.path("strict").asBoolean(), tool.toString());
    }
  }

  private static void assertClosed(JsonNode schema, String... fields) {
    List<String> required = new ArrayList<>();
    schema.path("required").forEach(name -> required.add(name.asText()));
    assertEquals(Set.of(fields), Set.copyOf(required),
        schema.toString());
    assertFalse(schema.path("additionalProperties").asBoolean(true),
        schema.toString());
  }

  final JsonNode sentFor(TurnRequest request,
      Function<ProviderSettings, ProviderSettings> change) {
    FakeProvider fake = fake(
        received -> FakeProvider.events(answer(List.of())));

    events(adapter(change.apply(settings(fake.endpoint())), new CountingKey()),
        request);

    return sentBody(fake, 0);
  }

  @Test
  void sendsARefusedResultWithItsCode() {
    PastTurn turn = new PastTurn(List.of(new ToolExchange(
        new ToolCall("call_a", "read_step", Map.of("id", "a")),
        ToolResult.refused("sem-acesso"))));

    JsonNode body = sentFor(requestAfter(List.of(turn)), settings -> settings);

    assertEquals(List.of(Sse.parse("{\"refused\":\"sem-acesso\"}")),
        toolResults(body).stream().map(Sse::parse).toList());
  }

  @Test
  void emitsNoCallThatTheTokenLimitCutInHalf() {
    TurnInference inference = against(request -> FakeProvider.events(
        Sse.join(opening(), cutOffCall("add_step", "{\"id\":"),
            ending(Outcome.TRUNCATION, List.of()))));

    List<InferenceEvent> events = events(inference, firstRequest());

    assertEquals(TurnStatus.TRUNCATED, endOf(events).status());
    assertFalse(hasCall(events), events.toString());
  }

  @Test
  void countsTheCachedTokensInTheInputAndPricesThem() {
    InferenceUsage usage = endOf(
        events(calling(List.of()), firstRequest())).usage();

    assertEquals(new InferenceUsage(modelVersion(), 1000, 50, 1790, 400, 100),
        usage);
  }

  private void assertRedirectIsNotFollowed(int status) {
    FakeProvider other = fake(
        request -> FakeProvider.events(answer(List.of())));
    FakeProvider fake = fake(request -> FakeProvider.redirect(status,
        URI.create(other.endpoint() + apiPath().substring("/v1".length()))));

    events(at(fake.endpoint(), new CountingKey()), firstRequest());
    settle();

    assertEquals(1, fake.received().size());
    assertEquals(0, other.received().size());
  }

  @Test
  void doesNotFollowAFoundRedirect() {
    assertRedirectIsNotFollowed(302);
  }

  @Test
  void doesNotFollowATemporaryRedirectThatKeepsTheBody() {
    assertRedirectIsNotFollowed(307);
  }

  @Test
  void logsAProviderFailureWithItsStatusAndNoSecretNorContent() {
    for (int status : new int[]{401, 429, 500}) {
      FakeProvider fake = fake(request -> failing(status));
      try (CapturedLog log = new CapturedLog()) {
        events(at(fake.endpoint(), new CountingKey()), firstRequest());

        assertEquals(CountingKey.MARKER, sentKey(fake.received().getFirst()));
        assertTrue(log.warnings()
            .stream()
            .anyMatch(line -> line.toLowerCase()
                .contains(provider().value())
                && line.contains(String.valueOf(status))),
            status + ": " + log.warnings());
        assertNoLeak(log.text());
      }
    }
  }

  @Test
  void endsWithoutAnEndWhenTheProviderHidesTheUsage() {
    FakeProvider fake = fake(
        request -> FakeProvider.events(answerWithoutUsage()));
    try (CapturedLog log = new CapturedLog()) {
      List<InferenceEvent> events = events(
          at(fake.endpoint(), new CountingKey()), firstRequest());

      assertEquals(List.of(), events);
      assertTrue(log.warnings()
          .stream()
          .anyMatch(line -> line.contains("answer without usage")),
          log.warnings().toString());
      assertNoLeak(log.text());
    }
  }

  @Test
  void logsNoSecretNorContentOnASuccessfulTurn() {
    String[] answer = Sse.join(opening(),
        whole(0, new ScriptedCall("add_step", Map.of("id", ANSWER_MARKER))),
        ending(Outcome.SUCCESS, List.of()));
    FakeProvider fake = fake(request -> FakeProvider.events(answer));
    try (CapturedLog log = new CapturedLog()) {
      List<InferenceEvent> events = events(
          at(fake.endpoint(), new CountingKey()), firstRequest());

      assertTrue(hasCall(events), events.toString());
      assertNoLeak(log.text());
    }
  }

  @Test
  void capturesWhatWouldBeLogged() {
    try (CapturedLog log = new CapturedLog()) {
      Logger.getLogger("dev.processplatform.canary")
          .fine(ANSWER_MARKER);

      assertTrue(log.text().contains(ANSWER_MARKER), log.text());
    }
  }

  @Test
  void showsNoKeyInTheAdapterTheSettingsNorTheEnd() {
    FakeProvider fake = fake(request -> failing(401));
    TurnInference inference = at(fake.endpoint(), new CountingKey());

    TurnEnded end = endOf(events(inference, firstRequest()));

    assertEquals(CountingKey.MARKER, sentKey(fake.received().getFirst()));
    assertNoLeak(inference.toString() + settings(fake.endpoint()) + end);
  }

  private static void assertNoLeak(String text) {
    assertFalse(text.contains(CountingKey.MARKER), text);
    assertFalse(text.contains(REQUEST_MARKER), text);
    assertFalse(text.contains(ANSWER_MARKER), text);
  }

  final TurnContinuation continuationOf(TurnInference inference) {
    TurnContinuation continuation = endOf(events(inference, firstRequest()))
        .continuation();
    assertNotNull(continuation);
    return continuation;
  }

  static PastTurn pastStep(String callId, TurnContinuation continuation) {
    return new PastTurn(
        List.of(new ToolExchange(
            new ToolCall(callId, STEP.name(), STEP.arguments()),
            ToolResult.of(Map.of("text", "feito")))),
        continuation);
  }

  @Test
  void keepsTheOutputTokensInTheContinuation() {
    TurnContinuation continuation = continuationOf(calling(List.of(STEP)));

    assertEquals(50, continuation.outputTokens());
    assertFalse(continuation.toString().contains("add_step"),
        continuation.toString());
  }

  private long ceilingFor(String instructions, List<PastTurn> history,
      int maxOutputTokens) {
    TurnRequest base = firstRequest();
    TurnRequest request = new TurnRequest(base.provider(), instructions,
        base.input(), base.tools(), history, maxOutputTokens, base.timeout());
    TokenPrices tiered = new TokenPrices(2_000_000, 2_500_000, 100_000,
        10_000_000, new TokenPrices.LongContext(272_000, 200, 150));
    ProviderSettings settings = new ProviderSettings("sem-chamada",
        URI.create("http://localhost:9/v1"), tiered, "", true);
    return adapter(settings, new CountingKey()).maxCostMicros(request);
  }

  @Test
  void addsEachByteOfTheRequestToTheCeilingAtTheCacheWritePrice() {
    long base = ceilingFor("a".repeat(100), List.of(), 1000);

    assertEquals(base + 250, ceilingFor("a".repeat(200), List.of(), 1000));
  }

  @Test
  void measuresTheRequestInUtf8Bytes() {
    long base = ceilingFor("a".repeat(100), List.of(), 1000);

    assertEquals(base + 500,
        ceilingFor("a".repeat(100) + "é".repeat(100), List.of(), 1000));
  }

  @Test
  void addsTheOutputLimitToTheCeiling() {
    long base = ceilingFor("a", List.of(), 1000);

    assertEquals(base + 10_000, ceilingFor("a", List.of(), 2000));
  }

  @Test
  void addsTheEarlierReasoningToTheCeiling() {
    long without = ceilingFor("a",
        List.of(pastStep("call_a", continuationWith(0))), 1000);
    long with = ceilingFor("a",
        List.of(pastStep("call_a", continuationWith(4000))), 1000);

    assertEquals(without + 10_000, with);
  }

  @Test
  void chargesTheCeilingOfAHugeRequestAtTheLongContextPrice() {
    long ceiling = ceilingFor("a".repeat(300_000), List.of(), 1000);

    assertTrue(ceiling > 1_515_000 && ceiling < 1_540_000,
        String.valueOf(ceiling));
  }

  private static TurnContinuation continuationWith(long outputTokens) {
    return new LangChain4jContinuation(AiMessage.from("x"), outputTokens);
  }
}
