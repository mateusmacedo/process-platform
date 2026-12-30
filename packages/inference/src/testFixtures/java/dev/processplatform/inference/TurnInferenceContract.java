package dev.processplatform.inference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.ToolRequested;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.OutputShape.ObjectOf;
import dev.processplatform.inference.domain.model.OutputShape.Text;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.ToolKind;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.helpers.test.AssertSubscriber;

/**
 * O que toda implementação de {@link TurnInference} cumpre, nos casos C1 a C12
 * do desenho dos adaptadores. A subclasse só monta o respondedor de cada
 * cenário; os pedidos e as exigências são daqui.
 */
@Timeout(60)
public abstract class TurnInferenceContract {

  /** Texto que toda entrada dos pedidos do contrato contém. */
  protected static final String INPUT_TEXT = "pessoa";

  private static final Duration PATIENCE = Duration.ofSeconds(10);

  // WHY: maior que o resto da volta do cenário de parada, para um cancelamento
  // ignorado ter tempo de entregar o fim.
  private static final Duration GRACE = Duration.ofMillis(900);

  private static final String RESULT_MARKER = "resultado-da-leitura";
  private static final String REFUSAL_CODE = "recusa-da-leitura";

  private static final ScriptedCall READ = new ScriptedCall("read_step",
      Map.of("id", "a"));
  private static final ScriptedCall ADD = new ScriptedCall("add_step",
      Map.of("id", "b"));

  /** O fornecedor que os pedidos do contrato indicam. */
  protected InferenceProvider provider() {
    return InferenceProvider.ANTHROPIC;
  }

  /**
   * Um respondedor cuja primeira volta pede estas chamadas, nesta ordem, e
   * termina com sucesso e consumo.
   */
  protected abstract TurnInference calling(List<ScriptedCall> calls);

  /**
   * Um respondedor cuja primeira volta não pede chamada e termina neste estado.
   * O consumo é maior que zero quando o modelo respondeu (inclusive recusa,
   * corte e saída fora do esquema) e {@link InferenceUsage#NONE} em
   * {@code LIMITED}, {@code UNAVAILABLE} e {@code MISCONFIGURED}.
   */
  protected abstract TurnInference ending(TurnStatus status);

  /**
   * Um respondedor cuja segunda volta só pede a chamada se o texto esperado
   * chegou a ele num resultado da primeira.
   */
  protected abstract TurnInference callingAfterReading(String expected,
      ScriptedCall call);

  /**
   * Um respondedor cuja primeira volta entrega a chamada e, só depois de uma
   * pausa menor que meio segundo, o fim.
   */
  protected abstract TurnInference pausingAfter(ScriptedCall call);

  @Test
  public void deliversTheWholeCallAndThenTheSuccessfulEnd() {
    List<InferenceEvent> events = events(calling(List.of(READ)), firstTurn());

    assertEquals(2, events.size(), events.toString());
    assertCall(READ, events.get(0));
    assertEquals(TurnStatus.COMPLETED, endOf(events).status());
  }

  @Test
  public void deliversTwoCallsInOrderWithDistinctIds() {
    List<InferenceEvent> events = events(calling(List.of(READ, ADD)),
        firstTurn());

    assertEquals(3, events.size(), events.toString());
    ToolCall first = assertCall(READ, events.get(0));
    ToolCall second = assertCall(ADD, events.get(1));
    assertNotEquals(first.callId(), second.callId());
    assertEquals(TurnStatus.COMPLETED, endOf(events).status());
  }

  @Test
  public void endsSuccessfullyWithoutCalls() {
    TurnEnded end = onlyEnd(calling(List.of()));

    assertEquals(TurnStatus.COMPLETED, end.status());
  }

  @Test
  public void givesTheResultOfTheEarlierCallToTheResponder() {
    TurnInference responder = callingAfterReading(RESULT_MARKER, ADD);

    List<InferenceEvent> events = events(responder, secondTurn());

    assertEquals(2, events.size(), events.toString());
    assertCall(ADD, events.get(0));
  }

  @Test
  public void givesTheRefusalOfTheEarlierCallToTheResponder() {
    TurnInference responder = callingAfterReading(REFUSAL_CODE, ADD);

    List<InferenceEvent> events = events(responder, secondTurn());

    assertEquals(2, events.size(), events.toString());
    assertCall(ADD, events.get(0));
  }

  @Test
  public void doesNotReactToWhatTheHistoryDoesNotCarry() {
    TurnInference responder = callingAfterReading("nunca-lido", ADD);

    List<InferenceEvent> events = events(responder, secondTurn());

    assertEquals(1, events.size(), events.toString());
    assertEquals(TurnStatus.COMPLETED, endOf(events).status());
  }

  @Test
  public void reportsARefusalOfTheModelWithItsUsage() {
    assertBilledEnd(TurnStatus.REFUSED);
  }

  @Test
  public void reportsATruncatedAnswer() {
    assertEquals(TurnStatus.TRUNCATED,
        onlyEnd(ending(TurnStatus.TRUNCATED)).status());
  }

  @Test
  public void reportsAnAnswerOutOfShape() {
    assertEquals(TurnStatus.OUT_OF_SHAPE,
        onlyEnd(ending(TurnStatus.OUT_OF_SHAPE)).status());
  }

  @Test
  public void reportsTheProviderLimitWithoutUsageNorCalls() {
    assertUnbilledEnd(TurnStatus.LIMITED);
  }

  @Test
  public void reportsAProviderThatIsDownWithoutUsage() {
    assertUnbilledEnd(TurnStatus.UNAVAILABLE);
  }

  @Test
  public void reportsARejectedCredentialOrModelWithoutUsage() {
    assertUnbilledEnd(TurnStatus.MISCONFIGURED);
  }

  @Test
  public void neverChargesMoreThanTheCeilingItAnnounced() {
    List<Long> costs = new ArrayList<>();

    costs.add(costWithinCeiling(calling(List.of(READ)), firstTurn()));
    costs.add(costWithinCeiling(calling(List.of(READ, ADD)), firstTurn()));
    costs.add(costWithinCeiling(calling(List.of()), firstTurn()));
    for (TurnStatus status : TurnStatus.values()) {
      if (status != TurnStatus.COMPLETED) {
        costs.add(costWithinCeiling(ending(status), firstTurn()));
      }
    }
    costs.add(costWithinCeiling(callingAfterReading(RESULT_MARKER, ADD),
        secondTurn()));
    costs.add(costWithinCeiling(pausingAfter(READ), firstTurn()));

    assertTrue(costs.stream().anyMatch(cost -> cost > 0),
        "nenhuma volta teve custo: o teto não foi exercitado");
  }

  @Test
  public void stopsWithoutAnEndWhenCancelled() {
    AssertSubscriber<InferenceEvent> subscriber = pausingAfter(READ)
        .turn(firstTurn())
        .subscribe()
        .withSubscriber(AssertSubscriber.create(Long.MAX_VALUE));
    subscriber.awaitNextItem(PATIENCE);

    subscriber.cancel();
    Uni.createFrom().voidItem().onItem().delayIt().by(GRACE)
        .await().atMost(PATIENCE);

    assertFalse(
        subscriber.getItems().stream().anyMatch(TurnEnded.class::isInstance),
        "a volta cancelada entregou o fim");
  }

  private TurnRequest firstTurn() {
    return request(List.of());
  }

  private TurnRequest secondTurn() {
    PastTurn read = new PastTurn(List.of(
        new ToolExchange(new ToolCall("call-a", "read_step", READ.arguments()),
            ToolResult.of(Map.of("text", RESULT_MARKER))),
        new ToolExchange(new ToolCall("call-b", "read_step", ADD.arguments()),
            ToolResult.refused(REFUSAL_CODE))));
    return request(List.of(read));
  }

  private TurnRequest request(List<PastTurn> history) {
    return new TurnRequest(provider(), "Monte o processo pedido.",
        Map.of("text", "a " + INPUT_TEXT + " pede um passo"),
        List.of(definition("read_step", ToolKind.READ),
            definition("add_step", ToolKind.PART)),
        history, 1000, PATIENCE);
  }

  private static ToolDefinition definition(String name, ToolKind kind) {
    return new ToolDefinition(name, "ferramenta do contrato", kind,
        new ObjectOf("argumentos", Map.of("id", new Text("o identificador"))));
  }

  private static List<InferenceEvent> events(TurnInference responder,
      TurnRequest request) {
    return responder.turn(request).collect().asList().await().atMost(PATIENCE);
  }

  private static TurnEnded endOf(List<InferenceEvent> events) {
    assertFalse(events.isEmpty(), "a volta saiu vazia");
    assertEquals(1,
        events.stream().filter(TurnEnded.class::isInstance).count(),
        events.toString());
    return assertInstanceOf(TurnEnded.class, events.get(events.size() - 1));
  }

  private static ToolCall assertCall(ScriptedCall expected,
      InferenceEvent event) {
    ToolCall call = assertInstanceOf(ToolRequested.class, event).call();
    assertEquals(expected.name(), call.name());
    assertEquals(expected.arguments(), call.arguments());
    assertFalse(call.callId().isBlank(), "chamada sem identificador");
    return call;
  }

  private TurnEnded onlyEnd(TurnInference responder) {
    List<InferenceEvent> events = events(responder, firstTurn());
    assertEquals(1, events.size(), events.toString());
    return endOf(events);
  }

  private void assertBilledEnd(TurnStatus status) {
    TurnEnded end = onlyEnd(ending(status));

    assertEquals(status, end.status());
    assertTrue(end.usage().inputTokens() > 0, end.usage().toString());
    assertTrue(end.usage().outputTokens() > 0, end.usage().toString());
  }

  private void assertUnbilledEnd(TurnStatus status) {
    TurnEnded end = onlyEnd(ending(status));

    assertEquals(status, end.status());
    assertEquals(InferenceUsage.NONE, end.usage());
  }

  private static long costWithinCeiling(TurnInference responder,
      TurnRequest request) {
    long ceiling = responder.maxCostMicros(request);
    long cost = endOf(events(responder, request)).usage().costMicros();
    assertTrue(cost <= ceiling,
        "a volta custou " + cost + " e o teto era " + ceiling);
    return cost;
  }
}
