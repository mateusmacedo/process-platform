package dev.processplatform.run.worker.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jboss.logmanager.ExtLogRecord;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.process.graph.domain.model.RunCorrelationKey;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion.Binding;
import dev.processplatform.process.graph.domain.model.RunKeyType;
import dev.processplatform.run.core.application.service.DeliverMessage;
import dev.processplatform.run.core.application.service.InMemoryMessageDestinations;
import dev.processplatform.run.core.application.service.InMemoryRetainedMessages;
import dev.processplatform.run.core.application.service.InMemoryRunTimeline;
import dev.processplatform.run.core.application.service.InMemoryRuns;
import dev.processplatform.run.core.application.service.PublishMessage;
import dev.processplatform.run.core.application.service.StartRig;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Accepted;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.CapturedLog;
import io.smallrye.mutiny.Uni;

/** As três mensagens da fila que entregam uma mensagem do processo. */
class MessageRoutesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final Clock CLOCK = Clock.fixed(
      Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);
  private static final String SENT = "run.message-sent.v1";
  private static final String PUBLISHED = "run.message-publication-requested.v1";
  private static final String REQUESTED = "run.message-requested.v1";
  private static final String SECRET = "Ana Confidencial";
  private static final Map<String, Object> VALUES = Map.of("cliente", SECRET);
  /** Chaves tiradas do dado secreto, para a linha provar que não o leva. */
  private static final RunCorrelationKey CUSTOMER = key("Cliente",
      "mensagem.cliente");
  private static final RunCorrelationKey ORDER = key("Pedido",
      "mensagem.numero");
  private static final MessageTarget SECOND = target("r-2");
  private static final MessageTarget THIRD = target("r-3");
  private static final Instant EXPIRY = CLOCK.instant()
      .plus(Duration.ofHours(24));

  private final List<RunId> delivered = new ArrayList<>();
  private final List<AddressedMessage> messages = new ArrayList<>();
  private final List<Candidate<MessageTarget>> waits = new ArrayList<>();
  private final InMemoryRetainedMessages retained = new InMemoryRetainedMessages();
  private MessageVerdict answer = new Accepted(List.of());
  private final List<String> measures = new ArrayList<>();
  private final MetricLines metrics = new MetricLines("run-worker", CLOCK,
      measures::add);
  private final StartRig rig = new StartRig(new CelExpressionEngine());
  private final PublishMessage publishMessage = new PublishMessage(
      (workspace, name) -> Uni.createFrom().item(() -> List.copyOf(waits)),
      new InMemoryMessageDestinations(), this::deliver, retained,
      rig.events(), new CelExpressionEngine(), CLOCK);
  private final InMemoryRuns runs = new InMemoryRuns();
  private final DeliverMessage deliverMessage = new DeliverMessage(runs,
      new InMemoryRunTimeline(), this::deliver, CLOCK);

  private static MessageTarget target(String run) {
    return new MessageTarget(new RunId(run), new ActivationId("token-1"));
  }

  private static RunCorrelationKey key(String name, String messagePath) {
    return new RunCorrelationKey("key-" + name, name,
        List.of(new RunCorrelationKey.Part("prop-" + name, name + " (campo)",
            RunKeyType.ANY, messagePath)));
  }

  private static RunKeyCriterion open(RunCorrelationKey key) {
    return new RunKeyCriterion(key, Binding.OPEN, Map.of(), List.of());
  }

  private static RunKeyCriterion filled(RunCorrelationKey key, Object value) {
    return new RunKeyCriterion(key, Binding.FILLED,
        Map.of("prop-" + key.name(), value), List.of());
  }

  /** A chave calculada pelos dados do processo da espera. */
  private static RunKeyCriterion fromContext(RunCorrelationKey key,
      Object value) {
    return new RunKeyCriterion(key, Binding.CONTEXT,
        Map.of("prop-" + key.name(), value), List.of());
  }

  private void awaits(MessageTarget target, RunKeyCriterion... keys) {
    waits.add(new Candidate<>(target, List.of(keys)));
  }

  private Uni<MessageVerdict> deliver(RunId run, AddressedMessage message) {
    return Uni.createFrom().item(() -> {
      delivered.add(run);
      messages.add(message);
      return answer;
    });
  }

  private static InboxMessage message(String type, String origin,
      ObjectNode body) {
    ObjectNode content = InboxSamples.envelope(type, "evt-9", "p-ana")
        .put("origin", origin);
    body.putObject("values").put("cliente", SECRET);
    content.set("body", body);
    return InboxMessage.parse(JSON, InboxSamples.event(type, content));
  }

  private static ObjectNode sending() {
    return JSON.createObjectNode().put("runId", "r-1").put("step", "x")
        .put("stepName", "Avisar").put("messageName", "pagamento");
  }

  private static InboxMessage sent() {
    return message(SENT, "run", sending());
  }

  private static InboxMessage sentToKeep() {
    return message(SENT, "run", sending().put("retention", "PT24H"));
  }

  private static InboxMessage published(String workspace) {
    return message(PUBLISHED, "integration",
        JSON.createObjectNode().put("workspaceId", workspace)
            .put("integrationId", "int-01").put("integrationName", "Gateway")
            .put("senderKey", "conta-7731").put("messageName", "pagamento"));
  }

  private static InboxMessage requested() {
    return message(REQUESTED, "run",
        JSON.createObjectNode().put("runId", "r-1")
            .put("activationId", "token-1").put("messageName", "pagamento")
            .put("messageId", "k-1"));
  }

  private void consume(InboxRoute route, InboxMessage message) {
    route.deliver(message).await().atMost(WAIT);
  }

  private void storeTheRun() {
    WorkspaceId workspace = new WorkspaceId("ws-1");
    ProcessRef process = new ProcessRef("p-buy", 2);
    runs.put(workspace, ProcessRun.start(
        new StartRequest(workspace, new RunId("r-1"), new CardId("c-1"),
            new BoardId("b-1"), new BindingRef("k-buy", 3), process,
            List.of(), Trigger.COLUMN, Optional.empty()),
        Optional.of(new PublishedVersion(process, "Compras", true)),
        new Authorship(workspace, Actor.system(),
            new IdempotencyKey("evt-start"), CLOCK.instant()))
        .state());
  }

  private JsonNode onlyMeasure() throws JsonProcessingException {
    assertEquals(1, measures.size());
    return JSON.readTree(measures.getFirst());
  }

  private void assertMeasured(String type, String result, int received)
      throws JsonProcessingException {
    JsonNode measure = onlyMeasure();
    assertEquals(received, measure.path("MessageDeliveries").asInt(-1));
    assertEquals(type, measure.path("messageType").asText());
    assertEquals("pagamento", measure.path("messageName").asText());
    assertEquals(result, measure.path("result").asText());
    assertEquals("ws-1", measure.path("workspaceId").asText());
    assertFalse(measures.getFirst().contains(SECRET), measures.getFirst());
  }

  private static String line(String type, String messageId, String result,
      String counts, String run, String activation, String origin) {
    return "Mensagem do processo consumida: tipo=" + type
        + " mensagem=pagamento messageId=" + messageId + " resultado="
        + result + " " + counts + " execução=" + run + " ativação="
        + activation + " " + origin + " eventId=evt-9";
  }

  /** A única linha, com o nível dela, sem o dado secreto. */
  private static String onlyLine(CapturedLog log, Level level) {
    ExtLogRecord line = log.lineStartingWith("Mensagem do processo consumida");
    assertEquals(1, log.messages().size());
    assertEquals(level, line.getLevel());
    assertFalse(line.getFormattedMessage().contains(SECRET),
        line.getFormattedMessage());
    return line.getFormattedMessage();
  }

  @Test
  void theSentMessageReachesTheWaitOfAnotherRun() throws Exception {
    awaits(target("r-1"));
    awaits(SECOND);
    MessageSentRoute route = new MessageSentRoute(publishMessage, metrics);

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      InboxMessage message = sent();
      consume(route, message);

      log.assertCorrelated("Mensagem do processo consumida", "ws-1",
          message.context().correlationId());
      assertEquals(List.of(line(SENT, "evt-9", "delivered",
          "esperas=1 receberam=1", "r-2", "token-1",
          "origem=run remetente=r-1")), log.messages());
    }
    assertEquals(SENT, route.type());
    assertEquals(List.of(new RunId("r-2")), delivered);
    assertEquals(List.of(new AddressedMessage("evt-9", "evt-9", "token-1",
        "pagamento", VALUES)), messages);
    assertMeasured(SENT, "delivered", 1);
  }

  /** A mensagem com um objeto e uma lista de objetos na carga. */
  private static InboxMessage structured(InboxMessage message) {
    ObjectNode values = (ObjectNode) message.body().path("values");
    values.removeAll();
    values.putObject("cliente").put("nome", "Ana").putObject("endereco")
        .put("numero", 7);
    values.putArray("itens").addObject().put("sku", "caixa-c");
    return message;
  }

  @Test
  void everyRouteCarriesTheObjectAndTheListOfTheLoad() {
    Map<String, Object> loaded = Map.of("cliente",
        Map.of("nome", "Ana", "endereco", Map.of("numero", 7.0)), "itens",
        List.of(Map.of("sku", "caixa-c")));
    awaits(SECOND);
    storeTheRun();

    consume(new MessageSentRoute(publishMessage, metrics),
        structured(sent()));
    consume(new MessagePublicationRequestedRoute(publishMessage, metrics),
        structured(published("ws-1")));
    consume(new MessageRequestedRoute(deliverMessage, metrics),
        structured(requested()));

    assertEquals(List.of(loaded, loaded, loaded),
        messages.stream().map(AddressedMessage::values).toList());
  }

  /**
   * NOTE: o evento intermediário, o Fim e a tarefa de envio saem na mesma
   * mensagem, que não diz o tipo do nó; muda só o endereço e o nome dele.
   */
  @ParameterizedTest
  @CsvSource({"x,Avisar", "fim,Avisar e encerrar", "sp/x,Avisar"})
  void theMessageOfEachEventOfTheFlowIsCountedOnce(String step, String name)
      throws Exception {
    awaits(SECOND);
    InboxMessage message = message(SENT, "run",
        sending().put("step", step).put("stepName", name));

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), message);

      assertEquals(line(SENT, "evt-9", "delivered", "esperas=1 receberam=1",
          "r-2", "token-1", "origem=run remetente=r-1"),
          onlyLine(log, Level.INFO));
    }
    assertMeasured(SENT, "delivered", 1);
  }

  @Test
  void theMessageNobodyAwaitsIsLoggedAndMeasuredAsZero() throws Exception {
    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), sent());

      assertEquals(List.of(line(SENT, "evt-9", "not_waiting",
          "esperas=0 receberam=0", "null", "null",
          "origem=run remetente=r-1")), log.messages());
    }
    assertMeasured(SENT, "not_waiting", 0);
  }

  @Test
  void theMessageThatTwoPredicatesTakeIsOneLineWithTheCount()
      throws Exception {
    awaits(SECOND, fromContext(CUSTOMER, SECRET));
    awaits(THIRD, fromContext(CUSTOMER, SECRET));
    awaits(target("r-4"), fromContext(CUSTOMER, "outra pessoa"));

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      InboxMessage message = sent();
      consume(new MessageSentRoute(publishMessage, metrics), message);

      log.assertCorrelated("Mensagem do processo consumida", "ws-1",
          message.context().correlationId());
      assertEquals(line(SENT, "evt-9", "delivered", "esperas=3 receberam=2",
          "null", "null", "origem=run remetente=r-1")
          + " destinos=[r-2/token-1, r-3/token-1] predicados=[Cliente]",
          onlyLine(log, Level.INFO));
    }
    assertEquals(List.of(new RunId("r-2"), new RunId("r-3")), delivered);
    assertMeasured(SENT, "delivered", 2);
  }

  @Test
  void theMessageThatNoPredicateTakesIsOneLineWithZero() throws Exception {
    awaits(SECOND, fromContext(CUSTOMER, "outra pessoa"));
    awaits(THIRD, fromContext(CUSTOMER, "mais outra"));

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), sent());

      assertEquals(line(SENT, "evt-9", "not_waiting", "esperas=2 receberam=0",
          "null", "null", "origem=run remetente=r-1"),
          onlyLine(log, Level.INFO));
    }
    assertEquals(List.of(), delivered);
    assertMeasured(SENT, "not_waiting", 0);
  }

  @Test
  void theOnlyPredicateNamesTheRunLikeAnyOtherWait() throws Exception {
    awaits(SECOND, fromContext(CUSTOMER, SECRET));

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), sent());

      assertEquals(line(SENT, "evt-9", "delivered", "esperas=1 receberam=1",
          "r-2", "token-1", "origem=run remetente=r-1")
          + " predicados=[Cliente]", onlyLine(log, Level.INFO));
    }
    assertMeasured(SENT, "delivered", 1);
  }

  @Test
  void theLineNamesOnlyTheFirstOfManyRunsAndCountsAll() throws Exception {
    for (int run = 2; run <= 8; run++) {
      awaits(target("r-" + run), fromContext(CUSTOMER, SECRET));
    }

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), sent());

      assertEquals(line(SENT, "evt-9", "delivered", "esperas=7 receberam=7",
          "null", "null", "origem=run remetente=r-1")
          + " destinos=[r-2/token-1, r-3/token-1, r-4/token-1, r-5/token-1,"
          + " r-6/token-1] predicados=[Cliente]", onlyLine(log, Level.INFO));
    }
    assertMeasured(SENT, "delivered", 7);
  }

  @Test
  void theAmbiguousKeyBesideAPredicateIsWarnedInTheSameLine()
      throws Exception {
    awaits(SECOND, filled(CUSTOMER, SECRET));
    awaits(THIRD, filled(CUSTOMER, SECRET));
    awaits(target("r-4"), fromContext(CUSTOMER, SECRET));

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), sent());

      assertEquals(line(SENT, "evt-9", "delivered", "esperas=3 receberam=1",
          "r-4", "token-1", "origem=run remetente=r-1")
          + " predicados=[Cliente] motivo=message_ambiguous candidatas=2"
          + " execuções=[r-2, r-3] chaves=[Cliente] propriedades=[]",
          onlyLine(log, Level.WARN));
    }
    assertMeasured(SENT, "delivered", 1);
  }

  @Test
  void theMessageTheQueueRepeatsIsLoggedAsRepeatedAndCountsNothing()
      throws Exception {
    awaits(SECOND, fromContext(CUSTOMER, SECRET));
    awaits(THIRD, fromContext(CUSTOMER, SECRET));
    MessageSentRoute route = new MessageSentRoute(publishMessage, metrics);
    consume(route, sent());
    measures.clear();

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(route, sent());

      assertEquals(line(SENT, "evt-9", "repeated", "esperas=2 receberam=0",
          "null", "null", "origem=run remetente=r-1")
          + " destinos=[r-2/token-1, r-3/token-1]", onlyLine(log, Level.INFO));
    }
    assertEquals(2, delivered.size());
    assertMeasured(SENT, "repeated", 0);
  }

  @Test
  void theMessageWithTwoCandidatesIsWarnedWithTheCountAndTheKeys()
      throws Exception {
    awaits(SECOND, open(CUSTOMER));
    awaits(THIRD, open(CUSTOMER));
    MessagePublicationRequestedRoute route = new MessagePublicationRequestedRoute(
        publishMessage, metrics);

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(route, published("ws-1"));

      assertEquals(line(PUBLISHED, "int-01:conta-7731", "ambiguous",
          "esperas=2 receberam=0", "null", "null",
          "origem=integration remetente=int-01")
          + " motivo=message_ambiguous candidatas=2 execuções=[r-2, r-3]"
          + " chaves=[Cliente] propriedades=[]", onlyLine(log, Level.WARN));
    }
    assertEquals(PUBLISHED, route.type());
    assertEquals(List.of(), delivered);
    assertMeasured(PUBLISHED, "ambiguous", 0);
  }

  @Test
  void theMessageThatDivergesInAKeyIsWarnedWithTheRunAndTheKey()
      throws Exception {
    awaits(SECOND, filled(CUSTOMER, SECRET), filled(ORDER, 8.0));
    ObjectNode body = sending();
    InboxMessage message = message(SENT, "run", body);
    ((ObjectNode) message.body().path("values")).put("numero", 774411);

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), message);

      String line = onlyLine(log, Level.WARN);
      assertEquals(line(SENT, "evt-9", "correlation_mismatch",
          "esperas=1 receberam=0", "null", "null",
          "origem=run remetente=r-1")
          + " motivo=correlation_mismatch candidatas=1 execuções=[r-2]"
          + " chaves=[Pedido] propriedades=[]", line);
    }
    assertFalse(measures.getFirst().contains("774411"), measures.getFirst());
    assertMeasured(SENT, "correlation_mismatch", 0);
  }

  @Test
  void theMessageWithoutADeclaredKeyIsWarnedWithTheProperty()
      throws Exception {
    awaits(SECOND, open(ORDER));

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), sentToKeep());

      assertEquals(line(SENT, "evt-9", "key_not_extracted",
          "esperas=1 receberam=0", "null", "null",
          "origem=run remetente=r-1")
          + " motivo=key_not_extracted candidatas=1 execuções=[r-2]"
          + " chaves=[] propriedades=[Pedido (campo)]",
          onlyLine(log, Level.WARN));
    }
    assertEquals(List.of(), retained.all());
    assertMeasured(SENT, "key_not_extracted", 0);
  }

  @Test
  void theMessageWithoutAWaitIsRetainedUntilTheDeclaredExpiry()
      throws Exception {
    awaits(SECOND, filled(CUSTOMER, "outra pessoa"));

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      InboxMessage message = sentToKeep();
      consume(new MessageSentRoute(publishMessage, metrics), message);

      log.assertCorrelated("Mensagem do processo consumida", "ws-1",
          message.context().correlationId());
      assertEquals(line(SENT, "evt-9", "retained", "esperas=1 receberam=0",
          "null", "null", "origem=run remetente=r-1") + " vence=" + EXPIRY,
          onlyLine(log, Level.INFO));
    }
    assertEquals(EXPIRY, retained.all().getFirst().expiresAt());
    assertMeasured(SENT, "retained", 0);
  }

  @Test
  void theRefusalOfTheChosenRunIsNotWarnedAgain() throws Exception {
    awaits(SECOND, open(CUSTOMER));
    answer = new Rejected(Rejected.Reason.CORRELATION_MISMATCH);

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(new MessageSentRoute(publishMessage, metrics), sent());

      assertEquals(line(SENT, "evt-9", "correlation_mismatch",
          "esperas=1 receberam=0", "r-2", "token-1",
          "origem=run remetente=r-1"), onlyLine(log, Level.INFO));
    }
    assertMeasured(SENT, "correlation_mismatch", 0);
  }

  @Test
  void thePublishedMessageIsKnownByTheKeyOfTheSender() throws Exception {
    awaits(SECOND);
    answer = new Accepted(List.of("cliente"));

    consume(new MessagePublicationRequestedRoute(publishMessage, metrics),
        published("ws-1"));

    assertEquals("int-01:conta-7731", messages.getFirst().messageId());
    assertEquals("evt-9", messages.getFirst().deliveryId());
    assertMeasured(PUBLISHED, "mismatched", 1);
  }

  @Test
  void refusesAPublicationForAnotherWorkspace() {
    MessagePublicationRequestedRoute route = new MessagePublicationRequestedRoute(
        publishMessage, metrics);
    InboxMessage foreign = published("ws-2");

    assertThrows(MalformedMessage.class, () -> route.deliver(foreign));
    assertEquals(List.of(), delivered);
    assertEquals(List.of(), measures);
  }

  @Test
  void theRequestedMessageReachesTheActivationItAddresses()
      throws Exception {
    storeTheRun();
    MessageRequestedRoute route = new MessageRequestedRoute(deliverMessage,
        metrics);

    try (CapturedLog log = CapturedLog.of(MessageReport.class)) {
      consume(route, requested());

      assertEquals(List.of(line(REQUESTED, "k-1", "delivered",
          "esperas=1 receberam=1", "r-1", "token-1",
          "origem=screen remetente=-")), log.messages());
    }
    assertEquals(REQUESTED, route.type());
    assertEquals(List.of(new AddressedMessage("k-1", "evt-9", "token-1",
        "pagamento", VALUES)), messages);
    assertMeasured(REQUESTED, "delivered", 1);
  }

  @Test
  void theRequestedMessageRefusedByTheEngineLeavesTheFactAndTheMeasure()
      throws Exception {
    storeTheRun();
    answer = new Rejected(Rejected.Reason.ACTIVATION_NOT_WAITING);

    consume(new MessageRequestedRoute(deliverMessage, metrics), requested());

    assertEquals(List.of("run.message-rejected.v1"),
        runs.facts().stream().map(RunFact::type).toList());
    assertMeasured(REQUESTED, "not_waiting", 0);
  }

  @Test
  void theRoutesOfTheApplicationMeasureThroughTheSharedLines() {
    assertEquals(SENT, new MessageSentRoute(publishMessage).type());
    assertEquals(PUBLISHED,
        new MessagePublicationRequestedRoute(publishMessage).type());
    assertEquals(REQUESTED, new MessageRequestedRoute(deliverMessage).type());
  }
}
