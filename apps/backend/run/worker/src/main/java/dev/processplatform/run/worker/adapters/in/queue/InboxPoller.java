package dev.processplatform.run.worker.adapters.in.queue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;
import org.jboss.logging.Logger;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MessageSpan;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.TraceParent;
import dev.processplatform.run.core.domain.model.InternalCommands;
import dev.processplatform.run.worker.config.LifecycleOrder;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.TimeoutException;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.infrastructure.Infrastructure;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.GetQueueAttributesResponse;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.MessageSystemAttributeName;
import software.amazon.awssdk.services.sqs.model.QueueAttributeName;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;

/**
 * O driver de long-polling da fila de entrada do {@code run} no container
 * (ADR 0040): recebe um lote, entrega cada mensagem à rota do tipo dela e
 * apaga só a que o caso de uso concluiu; o resto volta pela visibilidade da
 * fila e, depois das tentativas da redrive policy, vai para a DLQ.
 *
 * <p>
 * NOTE: um lote por vez, com as mensagens dele em paralelo; o próximo
 * recebimento só começa depois do lote. Na parada, o recebimento em espera é
 * cancelado, o lote em curso termina dentro do prazo de drenagem e nada novo
 * é recebido.
 */
@Readiness
@ApplicationScoped
public class InboxPoller implements HealthCheck {

  private static final Logger LOG = Logger.getLogger(InboxPoller.class);

  private static final String NAME = "run-inbox";
  private static final Messages MESSAGES = Messages
      .withSchemasAndCommands(InternalCommands.TYPES);
  // WHY: o recebimento espera até a espera do long polling; a margem cobre a
  // ida e a volta sem cortar a resposta que chega no fim da espera.
  private static final Duration RECEIVE_MARGIN = Duration.ofSeconds(10);
  private static final Duration CHECK_TIMEOUT = Duration.ofSeconds(10);
  private static final Duration FIRST_RETRY = Duration.ofSeconds(1);
  private static final Duration LAST_RETRY = Duration.ofSeconds(30);
  private static final double RETRY_JITTER = 0.2;
  private static final String RECEIVE_COUNT = MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT
      .toString();

  /** O que aconteceu com cada mensagem do lote. */
  enum Delivery {
    DELIVERED,
    UNROUTED,
    MALFORMED,
    FAILED
  }

  private final SqsAsyncClient sqs;
  private final InboxRoutes routes;
  private final InboxSettings settings;
  private final ObjectMapper mapper;
  private final MetricLines metrics;
  private final Clock clock;
  private final AtomicBoolean reading = new AtomicBoolean(false);
  private final AtomicBoolean stopping = new AtomicBoolean(false);
  // WHY: quem espera estes dois sinais pelo Mutiny usa uma cópia (`copy`): o
  // cancelamento de uma espera cancelaria o sinal para todas as outras.
  private final CompletableFuture<List<Message>> stopSignal = new CompletableFuture<>();
  private final CompletableFuture<Void> finished = new CompletableFuture<>();

  @Inject
  public InboxPoller(SqsAsyncClient sqs, InboxRoutes routes,
      InboxSettings settings, ObjectMapper mapper) {
    this(sqs, routes, settings, mapper, MetricLines.ofThisApplication(),
        Clock.systemUTC());
  }

  InboxPoller(SqsAsyncClient sqs, InboxRoutes routes, InboxSettings settings,
      ObjectMapper mapper, MetricLines metrics, Clock clock) {
    this.sqs = sqs;
    this.routes = routes;
    this.settings = settings;
    this.mapper = mapper;
    this.metrics = metrics;
    this.clock = clock;
  }

  void start(
      @Observes @Priority(LifecycleOrder.INBOX_START) StartupEvent event) {
    if (!settings.enabled()) {
      LOG.info("Leitura da run-inbox desligada (RUN_INBOX_ENABLED=false)");
      return;
    }
    String queueUrl = settings.queueUrl().orElseThrow(
        () -> new IllegalStateException("Falta RUN_INBOX_QUEUE_URL, a URL da"
            + " run-inbox, com a leitura da fila ligada"));
    requireVisibilityAboveDeadline(queueUrl);
    reading.set(true);
    Multi.createBy().repeating().uni(() -> receiveOrStop(queueUrl))
        .until(batch -> stopping.get())
        .onItem().transformToUniAndConcatenate(
            batch -> deliverAll(queueUrl, batch))
        .subscribe().with(ignored -> {
        }, this::stoppedByFailure, this::stopped);
    LOG.infof("Lendo a run-inbox: espera de %d s, até %d mensagens por vez,"
        + " prazo de %d s por mensagem e %d rotas",
        settings.waitTime().toSeconds(), settings.maxMessages(),
        settings.messageDeadline().toSeconds(), routes.size());
  }

  void stop(
      @Observes @Priority(LifecycleOrder.INBOX_STOP) ShutdownEvent event) {
    if (!reading.get()) {
      return;
    }
    stopping.set(true);
    stopSignal.complete(List.of());
    try {
      Uni.createFrom().completionStage(finished::copy).await()
          .atMost(settings.drainTimeout());
      LOG.info("Leitura da run-inbox parada, sem mensagem em curso");
    } catch (TimeoutException late) {
      LOG.warnf("Leitura da run-inbox não drenou em %d s; as mensagens em"
          + " curso voltam à fila pela visibilidade",
          settings.drainTimeout().toSeconds());
    }
  }

  @Override
  public HealthCheckResponse call() {
    boolean ready = !settings.enabled() || (reading.get() && !stopping.get());
    return HealthCheckResponse.named(NAME).status(ready)
        .withData("reading", reading.get()).build();
  }

  private void requireVisibilityAboveDeadline(String queueUrl) {
    GetQueueAttributesResponse attributes = Uni.createFrom()
        .completionStage(() -> sqs.getQueueAttributes(request -> request
            .queueUrl(queueUrl)
            .attributeNames(QueueAttributeName.VISIBILITY_TIMEOUT)))
        .await().atMost(CHECK_TIMEOUT);
    long visibility = Long.parseLong(
        attributes.attributes().get(QueueAttributeName.VISIBILITY_TIMEOUT));
    long deadline = settings.messageDeadline().toSeconds();
    if (visibility <= deadline) {
      throw new IllegalStateException("A visibilidade da run-inbox ("
          + visibility + " s) precisa passar do prazo por mensagem ("
          + deadline + " s)");
    }
  }

  private Uni<List<Message>> receiveOrStop(String queueUrl) {
    Uni<List<Message>> received = receive(queueUrl).onFailure()
        .invoke(failure -> LOG.warnf("Falha ao receber da run-inbox (%s);"
            + " nova tentativa com espera crescente",
            failure.getMessage()))
        .onFailure().retry().withBackOff(FIRST_RETRY, LAST_RETRY)
        .withJitter(RETRY_JITTER).indefinitely();
    Uni<List<Message>> stopped = Uni.createFrom()
        .completionStage(stopSignal::copy);
    return Uni.combine().any().of(received, stopped);
  }

  private Uni<List<Message>> receive(String queueUrl) {
    Duration callTimeout = settings.waitTime().plus(RECEIVE_MARGIN);
    ReceiveMessageRequest request = ReceiveMessageRequest.builder()
        .queueUrl(queueUrl).maxNumberOfMessages(settings.maxMessages())
        .waitTimeSeconds((int) settings.waitTime().toSeconds())
        .messageSystemAttributeNames(
            MessageSystemAttributeName.APPROXIMATE_RECEIVE_COUNT)
        .overrideConfiguration(override -> override.apiCallTimeout(callTimeout)
            .apiCallAttemptTimeout(callTimeout))
        .build();
    return Uni.createFrom().completionStage(() -> sqs.receiveMessage(request))
        .map(ReceiveMessageResponse::messages);
  }

  private Uni<Void> deliverAll(String queueUrl, List<Message> batch) {
    if (batch.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    return Multi.createFrom().iterable(batch).onItem()
        .transformToUniAndMerge(message -> handle(queueUrl, message))
        .collect().asList().invoke(this::summarize).replaceWithVoid();
  }

  // WHY: processo longo e concorrente; o que não é entrega roda sem o contexto
  // de trace que outra mensagem possa ter deixado na thread (ADR 0055).
  private Uni<Delivery> handle(String queueUrl, Message message) {
    try (MessageSpan untraced = MessageSpan.none()) {
      return dispatch(queueUrl, message);
    }
  }

  private Uni<Delivery> dispatch(String queueUrl, Message message) {
    InboxMessage parsed;
    try {
      parsed = InboxMessage.parse(mapper, message.body());
    } catch (MalformedMessage malformed) {
      LOG.errorf("Mensagem malformada na run-inbox, deixada para a DLQ:"
          + " messageId=%s recebimentos=%s motivo=%s", message.messageId(),
          receiveCount(message), malformed.getMessage());
      return Uni.createFrom().item(Delivery.MALFORMED);
    }
    Map<String, String> logFields = parsed.logFields();
    try (LogContext scope = LogContext.open(logFields)) {
      measureAge(parsed, message);
      Optional<InboxRoute> route = routes.find(parsed.type());
      if (route.isEmpty()) {
        LOG.warnf("Mensagem sem rota na run-inbox, deixada para a reentrega"
            + " e a DLQ: type=%s eventId=%s recebimentos=%s", parsed.type(),
            parsed.eventId(), receiveCount(message));
        return Uni.createFrom().item(Delivery.UNROUTED);
      }
      Optional<String> origin = TraceParent.of(detailOf(message));
      return Uni.createFrom()
          .deferred(() -> LogContext.within(logFields,
              () -> traced(route.get(), parsed, message, origin)))
          .runSubscriptionOn(Infrastructure.getDefaultWorkerPool())
          .ifNoItem().after(settings.messageDeadline()).fail()
          .call(() -> delete(queueUrl, message))
          .replaceWith(Delivery.DELIVERED).onFailure()
          .recoverWithItem(failure -> failed(logFields, parsed, message,
              failure));
    }
  }

  // WHY: a espera segura a thread de trabalho para o span cobrir a entrega
  // inteira, como nos consumidores em lote; o prazo cancela a entrega e fecha
  // o span.
  private Uni<Void> traced(InboxRoute route, InboxMessage parsed,
      Message message, Optional<String> origin) {
    try (MessageSpan span = MessageSpan.process(parsed.type(), origin,
        MESSAGES)) {
      return awaited(route, parsed, message, span);
    }
  }

  private Uni<Void> awaited(InboxRoute route, InboxMessage parsed,
      Message message, MessageSpan span) {
    try {
      String left = route.deliver(parsed).ifNoItem()
          .after(settings.messageDeadline()).fail().await().indefinitely();
      registerHandled(parsed, message, left);
      return Uni.createFrom().voidItem();
    } catch (RuntimeException failure) {
      span.failed(failure);
      return Uni.createFrom().failure(failure);
    }
  }

  /**
   * A linha da mensagem entregue, na thread que tem as chaves dela. NOTE: a
   * forma é a do {@code board-consumer} e a do {@code task-consumer}.
   */
  private static void registerHandled(InboxMessage parsed, Message message,
      String left) {
    if (!InboxRoute.OWN_LINE.equals(left)) {
      LOG.infof("Inbox message handled messageId=%s eventId=%s type=%s %s",
          message.messageId(), parsed.eventId(), parsed.type(), left);
    }
  }

  /** A idade do fato quando a mensagem chega, pelo {@code occurredAt}. */
  private void measureAge(InboxMessage parsed, Message message) {
    occurredAtOf(message).ifPresent(occurredAt -> metrics.milliseconds(
        MetricLines.MESSAGE_AGE, Duration.between(occurredAt, clock.instant()),
        Map.of("messageType", parsed.type())));
  }

  private Optional<Instant> occurredAtOf(Message message) {
    try {
      return Optional.of(
          Instant.parse(detailOf(message).path("occurredAt").asText("")));
    } catch (DateTimeParseException unreadable) {
      return Optional.empty();
    }
  }

  private JsonNode detailOf(Message message) {
    try {
      return mapper.readTree(message.body()).path("detail");
    } catch (JsonProcessingException unreadable) {
      return MissingNode.getInstance();
    }
  }

  private Uni<Void> delete(String queueUrl, Message message) {
    return Uni.createFrom()
        .completionStage(() -> sqs.deleteMessage(request -> request
            .queueUrl(queueUrl).receiptHandle(message.receiptHandle())))
        .replaceWithVoid();
  }

  private Delivery failed(Map<String, String> logFields, InboxMessage parsed,
      Message message, Throwable failure) {
    try (LogContext scope = LogContext.open(logFields)) {
      return failed(parsed, message, failure);
    }
  }

  private Delivery failed(InboxMessage parsed, Message message,
      Throwable failure) {
    LOG.warnf("Mensagem da run-inbox não concluída, volta pela visibilidade:"
        + " type=%s eventId=%s recebimentos=%s falha=%s motivo=%s",
        parsed.type(), parsed.eventId(), receiveCount(message),
        failure.getClass().getSimpleName(), failure.getMessage());
    return Delivery.FAILED;
  }

  private String receiveCount(Message message) {
    return message.attributesAsStrings().getOrDefault(RECEIVE_COUNT, "?");
  }

  private void summarize(List<Delivery> deliveries) {
    LOG.infof("Lote da run-inbox: recebidas=%d entregues=%d sem_rota=%d"
        + " malformadas=%d falhas=%d", deliveries.size(),
        count(deliveries, Delivery.DELIVERED),
        count(deliveries, Delivery.UNROUTED),
        count(deliveries, Delivery.MALFORMED),
        count(deliveries, Delivery.FAILED));
  }

  private static long count(List<Delivery> deliveries, Delivery wanted) {
    long total = 0;
    for (Delivery delivery : deliveries) {
      if (delivery == wanted) {
        total++;
      }
    }
    return total;
  }

  private void stopped() {
    reading.set(false);
    finished.complete(null);
  }

  private void stoppedByFailure(Throwable failure) {
    LOG.errorf(failure, "A leitura da run-inbox parou por falha");
    stopped();
  }
}
