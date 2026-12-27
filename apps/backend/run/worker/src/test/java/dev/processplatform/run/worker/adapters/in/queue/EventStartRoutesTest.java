package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.run.core.application.service.BroadcastSignal;
import dev.processplatform.run.core.application.service.InMemoryMessageDestinations;
import dev.processplatform.run.core.application.service.InMemoryRetainedMessages;
import dev.processplatform.run.core.application.service.PublishMessage;
import dev.processplatform.run.core.application.service.StartRig;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.CorrelationSamples;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.StartSamples;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;
import io.smallrye.mutiny.Uni;

/**
 * O sinal e a mensagem que chegam aos Inícios: a linha e a medida de cada
 * ocorrência, sem nenhum valor da carga nem da chave de correlação.
 */
class EventStartRoutesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");
  /** A categoria das linhas de cada classe do worker. */
  private static final String WORKER = "dev.processplatform.run.worker";
  private static final String THROWN = "run.signal-thrown.v1";
  private static final String SENT = "run.message-sent.v1";
  private static final String SIGNAL = "parada";
  private static final String MESSAGE = "pagamento";
  private static final String FIRST = "evt-9";
  private static final String SECOND = "evt-10";
  private static final String SECRET = "Ana Confidencial";
  private static final int NUMBER = 774411;
  private static final String OCCURRED = "Ocorrência de Início";
  private static final String CONSUMED = "Mensagem do processo consumida";
  private static final String REACH = "SignalBroadcastReach";

  private final CelExpressionEngine expressions = new CelExpressionEngine();
  private final StartRig rig = new StartRig(expressions);
  private final List<RunId> hearing = new ArrayList<>();
  private final List<Candidate<MessageTarget>> waits = new ArrayList<>();
  private final InMemoryRetainedMessages retained = new InMemoryRetainedMessages();
  private final List<String> measures = new ArrayList<>();
  private final MetricLines metrics = new MetricLines("run-worker",
      StartRig.CLOCK, measures::add);
  private final SignalThrownRoute signals = new SignalThrownRoute(
      new BroadcastSignal(
          (workspace, signal) -> Uni.createFrom().item(List.copyOf(hearing)),
          (run, broadcast) -> Uni.createFrom().item(true), rig.events()),
      metrics);
  private final MessageSentRoute messages = new MessageSentRoute(
      new PublishMessage(
          (workspace, name) -> Uni.createFrom().item(List.copyOf(waits)),
          new InMemoryMessageDestinations(),
          (run, message) -> Uni.createFrom().item(new Accepted(List.of())),
          retained, rig.events(), expressions, StartRig.CLOCK),
      metrics);

  /** Dois processos, cada um com um Início inscrito no sinal. */
  private void subscribeTwoProcessesToTheSignal() {
    ProcessRef sale = new ProcessRef("p-sell", 1);
    for (ProcessRef process : List.of(StartSamples.PROCESS, sale)) {
      rig.processes().publish(process, StartSamples.PROCESS_NAME,
          StartGraphs.alternatives(StartGraphs.bySignal("s-1", SIGNAL)));
    }
    rig.subscriptions().put(StartSamples.bindingIn(WORKSPACE,
        StartSamples.bySignal("s-1", SIGNAL)));
    rig.subscriptions()
        .put(new StartBinding(WORKSPACE, StartSamples.BOARD,
            new BindingRef("k-sell", 1), sale, "Vendas", StartSamples.ACTIVATED,
            List.of(StartSamples.bySignal("s-1", SIGNAL))));
  }

  /** O processo com um Início à espera da mensagem, com a chave do pedido. */
  private void subscribeTheProcessToTheMessage() {
    rig.processes().publish(StartSamples.PROCESS, StartSamples.PROCESS_NAME,
        StartGraphs.alternatives(StartGraphs.byMessage("s-1", "pedido"))
            .withDeclarations(CorrelationGraphs.orderOnly()));
    rig.subscriptions().put(StartSamples.bindingIn(WORKSPACE,
        StartSamples.byMessage("s-1", MESSAGE)));
  }

  private static InboxMessage read(String type, String eventId, int depth,
      ObjectNode body) {
    ObjectNode envelope = InboxSamples.envelope(type, eventId, "system")
        .put("origin", "run").put("chainDepth", depth);
    envelope.set("body", body);
    return InboxMessage.parse(JSON, InboxSamples.event(type, envelope));
  }

  private static InboxMessage thrownAt(int depth) {
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("step", "x").put("stepName", "Avisar").put("signalName", SIGNAL);
    body.putObject("values").put("cliente", SECRET);
    return read(THROWN, FIRST, depth, body);
  }

  private static InboxMessage sent(String eventId) {
    ObjectNode body = JSON.createObjectNode().put("runId", "r-1")
        .put("step", "x").put("stepName", "Avisar").put("messageName", MESSAGE)
        .put("retention", "PT24H");
    body.putObject("values").put("cliente", SECRET).put("numero", NUMBER);
    return read(SENT, eventId, 0, body);
  }

  private static void consume(InboxRoute route, InboxMessage message) {
    route.deliver(message).await().atMost(WAIT);
  }

  /** A execução que a ocorrência de índice dado pediu ao quadro. */
  private String runOf(int requested) {
    return rig.occurrences().requested().get(requested).occurrence().run()
        .value();
  }

  private List<JsonNode> measured(String metric)
      throws JsonProcessingException {
    List<JsonNode> found = new ArrayList<>();
    for (String line : measures) {
      JsonNode measure = JSON.readTree(line);
      if (measure.has(metric)) {
        found.add(measure);
      }
    }
    return found;
  }

  /** O gatilho e o resultado de cada medida de ocorrência, na ordem. */
  private List<String> occurrencesMeasured() throws JsonProcessingException {
    return measured(MetricLines.START_OCCURRENCES).stream()
        .map(measure -> measure.path("trigger").asText() + " "
            + measure.path("result").asText() + " "
            + measure.path("workspaceId").asText() + " "
            + measure.path(MetricLines.START_OCCURRENCES).asInt())
        .toList();
  }

  private static String occurrence(String binding, String trigger,
      String event, String cause, String rest) {
    return OCCURRED + ": " + binding + " nó=s-1 gatilho=" + trigger
        + " evento=" + event + " occurrenceId=b-1/"
        + binding.substring("vínculo=".length(), binding.indexOf(' '))
        + "/s-1/" + cause + " " + rest + " eventId=" + cause;
  }

  private static String consumed(String eventId, String rest) {
    return CONSUMED + ": tipo=" + SENT + " mensagem=pagamento messageId="
        + eventId + " " + rest + " origem=run remetente=r-1 eventId=" + eventId;
  }

  private Optional<StartRefusal> refusalOnTheBinding() {
    return rig.subscriptions().lastIn(WORKSPACE, StartSamples.BOARD).await()
        .atMost(WAIT).stream().findFirst().flatMap(LastStart::refusal);
  }

  @Test
  void theSignalReachesTheWaitingRunAndTheStartOfEachProcess()
      throws Exception {
    hearing.add(new RunId("r-2"));
    subscribeTwoProcessesToTheSignal();
    InboxMessage message = thrownAt(0);

    try (CapturedLog log = CapturedLog.of(WORKER)) {
      consume(signals, message);

      assertEquals(
          List.of(
              "Sinal difundido: sinal=parada inscritas=1 entregues=1"
                  + " inícios=2 encerradas=[] lançou=r-1 eventId=evt-9",
              occurrence("vínculo=k-buy versão=3", "signal", SIGNAL, FIRST,
                  "resultado=fired run=" + runOf(0)),
              occurrence("vínculo=k-sell versão=1", "signal", SIGNAL, FIRST,
                  "resultado=fired run=" + runOf(1))),
          log.messages());
      log.assertCorrelated(OCCURRED, "ws-1",
          message.context().correlationId());
    }
    JsonNode reach = measured(REACH).getFirst();
    assertEquals(3, reach.path(REACH).asInt());
    assertEquals("1", reach.path("subscribed").asText());
    assertEquals("2", reach.path("started").asText());
    assertEquals(List.of("signal fired ws-1 1", "signal fired ws-1 1"),
        occurrencesMeasured());
  }

  @Test
  void theSignalTheQueueRepeatsStartsNothingNew() throws Exception {
    subscribeTwoProcessesToTheSignal();
    consume(signals, thrownAt(0));
    measures.clear();

    try (CapturedLog log = CapturedLog.of(StartReport.class)) {
      consume(signals, thrownAt(0));

      assertEquals(
          List.of(
              occurrence("vínculo=k-buy versão=3", "signal", SIGNAL, FIRST,
                  "resultado=repeated run=" + runOf(0)),
              occurrence("vínculo=k-sell versão=1", "signal", SIGNAL, FIRST,
                  "resultado=repeated run=" + runOf(1))),
          log.messages());
      assertEquals(List.of(), log.warnings());
    }
    assertEquals(2, rig.requested().size());
    assertEquals(List.of("signal repeated ws-1 1", "signal repeated ws-1 1"),
        occurrencesMeasured());
  }

  @Test
  void theChainAboveTheLimitIsRefusedWithItsDepthAndTheSignal()
      throws Exception {
    subscribeTwoProcessesToTheSignal();

    try (CapturedLog log = CapturedLog.of(StartReport.class)) {
      consume(signals, thrownAt(5));

      assertEquals(
          OCCURRED + " recusada: vínculo=k-buy versão=3 nó=s-1 gatilho=signal"
              + " evento=parada occurrenceId=b-1/k-buy/s-1/evt-9"
              + " resultado=refused motivo=chain-too-deep profundidade=6"
              + " processo=p-buy versãoDoProcesso=2 eventId=evt-9",
          log.messages().getFirst());
      assertEquals(2, log.warnings().size());
    }
    assertEquals(List.of(), rig.requested());
    assertEquals(0, measured(REACH).getFirst().path(REACH).asInt(-1));
    assertEquals(List.of("signal refused ws-1 1", "signal refused ws-1 1"),
        occurrencesMeasured());
    assertEquals(Optional.of(StartRefusal.CHAIN_TOO_DEEP),
        refusalOnTheBinding());
  }

  @Test
  void theLastDepthOfTheChainStillStarts() {
    subscribeTwoProcessesToTheSignal();

    consume(signals, thrownAt(4));

    assertEquals(2, rig.requested().size());
  }

  @Test
  void theMessageNobodyAwaitsStartsTheProcess() throws Exception {
    subscribeTheProcessToTheMessage();
    InboxMessage message = sent(FIRST);

    try (CapturedLog log = CapturedLog.of(WORKER)) {
      consume(messages, message);

      assertEquals(
          List.of(
              consumed(FIRST, "resultado=started esperas=0 receberam=0"
                  + " execução=" + runOf(0) + " ativação=null"),
              occurrence("vínculo=k-buy versão=3", "message", MESSAGE, FIRST,
                  "resultado=fired run=" + runOf(0))),
          log.messages());
      log.assertCorrelated(OCCURRED, "ws-1",
          message.context().correlationId());
    }
    assertEquals("started", measured(MetricLines.MESSAGE_DELIVERIES).getFirst()
        .path("result").asText());
    assertEquals(List.of("message fired ws-1 1"), occurrencesMeasured());
    assertEquals(List.of(), retained.all());
  }

  @Test
  void theMessageOfTheKeyOfAnOpenRunIsDeliveredAndStartsNothing()
      throws Exception {
    subscribeTheProcessToTheMessage();
    waits.add(new Candidate<>(
        new MessageTarget(new RunId("r-2"), new ActivationId("token-1")),
        List.of(CorrelationSamples.filled(CorrelationSamples.ORDER,
            (double) NUMBER))));

    try (CapturedLog log = CapturedLog.of(WORKER)) {
      consume(messages, sent(FIRST));

      assertEquals(
          List.of(consumed(FIRST, "resultado=delivered esperas=1 receberam=1"
              + " execução=r-2 ativação=token-1")),
          log.messages());
    }
    assertEquals(List.of(), rig.requested());
    assertEquals("delivered", measured(MetricLines.MESSAGE_DELIVERIES)
        .getFirst().path("result").asText());
    assertEquals(List.of(), occurrencesMeasured());
  }

  /**
   * NOTE: a execução da primeira mensagem ainda não nasceu no quadro, e a
   * segunda não abre outra: fica guardada para ela, sem aviso.
   */
  @Test
  void theSecondMessageOfTheKeyWaitsForTheRunTheFirstOneStarted()
      throws Exception {
    subscribeTheProcessToTheMessage();
    consume(messages, sent(FIRST));
    measures.clear();

    try (CapturedLog log = CapturedLog.of(WORKER)) {
      consume(messages, sent(SECOND));

      assertEquals(
          List.of(
              consumed(SECOND, "resultado=retained esperas=0 receberam=0"
                  + " execução=null ativação=null")
                  + " vence=2026-12-11T12:00:00Z",
              "Início não disparado: outra execução já tem a chave de"
                  + " correlação vínculo=k-buy nó=s-1 evento=pagamento"
                  + " occurrenceId=b-1/k-buy/s-1/evt-10 chave=Pedido run="
                  + runOf(0) + " desde=2026-12-10T12:00:00Z eventId=evt-10"),
          log.messages());
      assertEquals(Level.INFO,
          log.lineStartingWith("Início não disparado").getLevel());
      assertEquals(List.of(), log.warnings());
    }
    assertEquals(1, rig.requested().size());
    assertEquals(1, retained.all().size());
    assertEquals("retained", measured(MetricLines.MESSAGE_DELIVERIES)
        .getFirst().path("result").asText());
    assertEquals(List.of(), occurrencesMeasured());
  }

  @Test
  void theMessageTheQueueRepeatsStartsNothingNew() throws Exception {
    subscribeTheProcessToTheMessage();
    consume(messages, sent(FIRST));
    measures.clear();

    try (CapturedLog log = CapturedLog.of(WORKER)) {
      consume(messages, sent(FIRST));

      assertEquals(
          List.of(
              consumed(FIRST, "resultado=repeated esperas=0 receberam=0"
                  + " execução=" + runOf(0) + " ativação=null"),
              OCCURRED + " repetida: gatilho=message"
                  + " occurrenceId=b-1/k-buy/s-1/evt-9 resultado=repeated run="
                  + runOf(0) + " eventId=evt-9"),
          log.messages());
    }
    assertEquals(1, rig.requested().size());
    assertEquals(List.of("message repeated ws-1 1"), occurrencesMeasured());
  }

  @Test
  void theVersionThatIsNoLongerActiveIsRefusedAndShownOnTheBinding()
      throws Exception {
    subscribeTheProcessToTheMessage();
    rig.processes().deactivate(StartSamples.PROCESS);

    try (CapturedLog log = CapturedLog.of(StartReport.class)) {
      consume(messages, sent(FIRST));

      assertEquals(
          List.of(OCCURRED + " recusada: vínculo=k-buy versão=3 nó=s-1"
              + " gatilho=message evento=pagamento"
              + " occurrenceId=b-1/k-buy/s-1/evt-9 resultado=refused"
              + " motivo=version-inactive profundidade=1 processo=p-buy"
              + " versãoDoProcesso=2 eventId=evt-9"),
          log.messages());
      assertEquals(1, log.warnings().size());
    }
    assertEquals(List.of("message refused ws-1 1"), occurrencesMeasured());
    assertEquals(Optional.of(StartRefusal.VERSION_INACTIVE),
        refusalOnTheBinding());
  }

  /** O valor da carga e o da chave, procurados em cada linha e medida. */
  @Test
  void noLineAndNoMeasureCarriesAValueOfTheEventOrOfTheKey() {
    subscribeTwoProcessesToTheSignal();
    List<String> lines = new ArrayList<>();

    try (CapturedLog log = CapturedLog.of(WORKER)) {
      consume(signals, thrownAt(5));
      consume(signals, thrownAt(0));
      subscribeTheProcessToTheMessage();
      consume(messages, sent("evt-m1"));
      consume(messages, sent("evt-m2"));
      consume(messages, sent("evt-m1"));
      rig.processes().deactivate(StartSamples.PROCESS);
      consume(messages, sent("evt-m3"));
      lines.addAll(log.messages());
    }
    lines.addAll(measures);

    for (String told : List.of("motivo=chain-too-deep",
        "motivo=version-inactive", "resultado=fired", "resultado=repeated",
        "Início não disparado")) {
      assertTrue(lines.stream().anyMatch(line -> line.contains(told)), told);
    }
    for (String line : lines) {
      assertFalse(line.contains(SECRET), line);
      assertFalse(line.contains(String.valueOf(NUMBER)), line);
    }
  }
}
