package dev.processplatform.integration.consumer.floci;

import java.time.Clock;
import dev.processplatform.integration.core.application.service.ShutDownWorkspace;
import dev.processplatform.integration.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.integration.core.application.service.InMemoryWebhooks;
import dev.processplatform.integration.core.application.service.InMemoryMachineClients;
import dev.processplatform.integration.core.application.service.InMemoryInboundIntegrations;
import dev.processplatform.integration.core.application.service.NoWorkspaceDeleted;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;

import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.integration.consumer.adapters.in.queue.DeliveriesHandler;
import dev.processplatform.integration.consumer.adapters.in.queue.InboxHandler;
import dev.processplatform.integration.consumer.adapters.in.stream.DeliverySweepHandler;
import dev.processplatform.integration.consumer.adapters.out.http.DestinationGuard;
import dev.processplatform.integration.consumer.adapters.out.http.VertxWebhookSender;
import dev.processplatform.integration.consumer.adapters.out.queue.DeliveryMessages;
import dev.processplatform.integration.consumer.adapters.out.queue.SqsDeliveryQueue;
import dev.processplatform.integration.core.application.service.AttemptDelivery;
import dev.processplatform.integration.core.application.service.ChangeWebhook;
import dev.processplatform.integration.core.application.service.CreateWebhook;
import dev.processplatform.integration.core.application.service.FanOutEvent;
import dev.processplatform.integration.core.application.service.RedeliverDelivery;
import dev.processplatform.integration.core.application.service.RemoveWebhook;
import dev.processplatform.integration.core.application.service.SweepDueDeliveries;
import dev.processplatform.integration.core.domain.model.DeliveryAttempt;
import dev.processplatform.integration.core.domain.model.IdempotencyKey;
import dev.processplatform.integration.core.domain.model.IntegrationPermission;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WebhookDelivery;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WebhookPayload;
import dev.processplatform.integration.core.domain.model.WebhookSecret;
import dev.processplatform.integration.core.domain.model.WorkspaceGrants;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.Grants;
import dev.processplatform.integration.core.domain.port.out.WebhookDeliveries;
import dev.processplatform.integration.persistence.DynamoReceipts;
import dev.processplatform.integration.persistence.DynamoWebhookDeliveries;
import dev.processplatform.integration.persistence.DynamoWebhookSubscriptions;
import dev.processplatform.integration.persistence.SecretsManagerWebhookSecrets;
import dev.processplatform.integration.persistence.TableName;
import dev.processplatform.integration.persistence.WebhookSecretPrefix;
import dev.processplatform.outbox.ContractSchemas;
import io.smallrye.mutiny.Uni;
import io.vertx.core.Vertx;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.secretsmanager.SecretsManagerAsyncClient;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;
import software.amazon.awssdk.services.sqs.model.ChangeMessageVisibilityRequest;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

/**
 * A base dos testes de entrega contra o Floci: os adaptadores reais (tabela,
 * filas e Secrets Manager) e os casos de uso e handlers montados à mão, com um
 * workspace novo por teste. A limpeza apaga só o que o próprio teste gravou.
 *
 * <p>
 * WHY: a varredura lê o índice global de entregas vencidas; o decorador de
 * {@link #scopedTo} deixa passar só as do workspace do teste, e as mensagens
 * alheias das filas voltam para a fila sem serem apagadas.
 *
 * <p>
 * NOTE: estes testes não convivem com os mapeamentos de fila da função de
 * entrega implantada no Floci, que consumiria as mensagens do teste.
 */
public abstract class FlociDeliveryScenario {

  protected static final String TABLE = "process-platform-local-integration";
  protected static final String SECRET_PREFIX = "process-platform/local/integration/webhooks/";
  protected static final String EVENT = "card.moved.v1";
  protected static final String ENVELOPE = WebhookPayload.ENVELOPE_TYPE;
  protected static final ObjectMapper JSON = new ObjectMapper();
  protected static final Duration WAIT = Duration.ofSeconds(60);
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final String INBOX = "process-platform-local-integration-inbox";
  private static final String DELIVERIES = "process-platform-local-integration-deliveries";
  private static final PersonId ANA = new PersonId("p-floci-ana");
  private static final StaticCredentialsProvider CREDENTIALS = StaticCredentialsProvider
      .create(AwsBasicCredentials.create("test", "test"));

  protected final ContractSchemas contracts = new ContractSchemas();
  protected final String run = UUID.randomUUID().toString();
  protected final WorkspaceId workspace = new WorkspaceId("w-floci-" + run);
  protected final MutableClock clock = new MutableClock(
      Instant.now().truncatedTo(ChronoUnit.MILLIS));
  protected final Vertx vertx = Vertx.vertx();
  protected final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(CREDENTIALS).build();
  protected final SecretsManagerAsyncClient secretsClient = SecretsManagerAsyncClient
      .builder().endpointOverride(FLOCI)
      .region(Region.US_EAST_1).credentialsProvider(CREDENTIALS).build();
  protected final SqsAsyncClient sqs = SqsAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(CREDENTIALS).build();
  protected final TableName table = new TableName(TABLE);
  protected final DynamoWebhookSubscriptions subscriptions = new DynamoWebhookSubscriptions(
      dynamo, table);
  protected final DynamoWebhookDeliveries storedDeliveries = new DynamoWebhookDeliveries(
      dynamo, table);
  protected final WebhookDeliveries deliveries = scopedTo(storedDeliveries,
      workspace);
  protected final DynamoReceipts receipts = new DynamoReceipts(dynamo, table);
  protected final SecretsManagerWebhookSecrets secrets = new SecretsManagerWebhookSecrets(
      secretsClient,
      new WebhookSecretPrefix(SECRET_PREFIX));
  protected final Grants grants = requested -> Uni.createFrom().item(
      new WorkspaceGrants(requested, ANA,
          Set.of(IntegrationPermission.MANAGE_WORKSPACE)));
  protected final String inboxUrl = queueUrl(INBOX);
  protected final String deliveriesUrl = queueUrl(DELIVERIES);
  protected final SqsDeliveryQueue queue = new SqsDeliveryQueue(sqs,
      deliveriesUrl);
  protected final CreateWebhook create = new CreateWebhook(grants,
      subscriptions,
      receipts, secrets, clock, true,
      new CreateWebhook.Generators(
          () -> new WebhookId("sub-" + UUID.randomUUID()),
          () -> WebhookSecret.generate(new SecureRandom())));
  protected final ChangeWebhook change = new ChangeWebhook(grants,
      subscriptions, receipts, clock, true);
  protected final RemoveWebhook remove = new RemoveWebhook(grants,
      subscriptions, receipts, secrets, clock);
  protected final RedeliverDelivery redeliver = new RedeliverDelivery(grants,
      subscriptions, storedDeliveries, receipts,
      clock);
  protected final FanOutEvent fanOut = new FanOutEvent(subscriptions,
      storedDeliveries, queue, clock);
  protected final InboxHandler inboxHandler = new InboxHandler(JSON, fanOut,
      new ShutDownWorkspace(new InMemoryWorkspaceClosures(),
          new InMemoryInboundIntegrations(), new InMemoryMachineClients(),
          new InMemoryWebhooks(), Clock.systemUTC()));
  private final List<WebhookId> webhooks = new ArrayList<>();

  /** A janela da varredura vê só as entregas do workspace deste teste. */
  @SuppressWarnings("unchecked")
  static WebhookDeliveries scopedTo(WebhookDeliveries real,
      WorkspaceId workspace) {
    return (WebhookDeliveries) Proxy.newProxyInstance(
        WebhookDeliveries.class.getClassLoader(),
        new Class<?>[]{WebhookDeliveries.class}, (proxy, method, args) -> {
          Object result = method.invoke(real, args);
          if (!"due".equals(method.getName())) {
            return result;
          }
          return ((Uni<List<WebhookDelivery>>) result).map(due -> due.stream()
              .filter(delivery -> delivery.workspace().equals(workspace))
              .toList());
        });
  }

  @AfterEach
  void removeTheWorkspace() {
    for (WebhookId webhook : webhooks) {
      secrets.remove(workspace, webhook).await().atMost(WAIT);
    }
    for (Map<String, AttributeValue> item : workspaceItems()) {
      dynamo.deleteItem(DeleteItemRequest.builder().tableName(TABLE)
          .key(Map.of("pk", item.get("pk"), "sk", item.get("sk"))).build())
          .join();
    }
    vertx.close().toCompletionStage().toCompletableFuture().join();
    dynamo.close();
    secretsClient.close();
    sqs.close();
  }

  protected final CreateWebhook.Created subscribe(String url) {
    CreateWebhook.Created created = create.execute(new CreateWebhook.Command(
        workspace, new IdempotencyKey("create-" + UUID.randomUUID()),
        "Teste Floci", url, List.of(EVENT), true)).await().atMost(WAIT);
    webhooks.add(created.subscription().id());
    return created;
  }

  protected final String busEvent(String eventId) {
    ObjectNode event = JSON.createObjectNode();
    event.put("detail-type", EVENT);
    ObjectNode detail = event.putObject("detail");
    detail.put("eventId", eventId);
    detail.put("workspaceId", workspace.value());
    detail.put("occurredAt", clock.instant().toString());
    detail.putObject("body").put("fromColumnId", "c-1")
        .put("toColumnId", "c-2").put("position", "a0");
    return event.toString();
  }

  protected final void sendToInbox(String busEvent) {
    sqs.sendMessage(SendMessageRequest.builder().queueUrl(inboxUrl)
        .messageBody(busEvent).build()).join();
  }

  protected final DeliveriesHandler deliveriesHandler(Set<String> allowlist) {
    AttemptDelivery attempt = new AttemptDelivery(storedDeliveries,
        subscriptions, secrets, new VertxWebhookSender(vertx,
            DestinationGuard.of(vertx, "local", allowlist)),
        clock, () -> 0.5, NoWorkspaceDeleted.check());
    return new DeliveriesHandler(JSON, attempt);
  }

  protected final DeliverySweepHandler sweepHandler() {
    return new DeliverySweepHandler(
        new SweepDueDeliveries(deliveries, queue, clock, 50));
  }

  protected final List<Message> drainInbox(int minimum) {
    return drain(inboxUrl, this::isOurBusEvent, minimum);
  }

  private boolean isOurBusEvent(String body) {
    try {
      return JSON.readTree(body).path("detail").path("workspaceId")
          .asText("").equals(workspace.value());
    } catch (IOException notJson) {
      return false;
    }
  }

  protected final List<Message> drainDeliveries(int minimum) {
    return drain(deliveriesUrl, body -> {
      try {
        return DeliveryMessages.decode(body).workspace().equals(workspace);
      } catch (IOException | IllegalArgumentException notOurs) {
        return false;
      }
    }, minimum);
  }

  /**
   * Entrega as mensagens ao handler como o lote da Lambda, e apaga as que não
   * falharam. Devolve a resposta do handler.
   */
  protected final String invoke(RequestStreamHandler handler, String queueUrl,
      List<Message> messages) throws IOException {
    ObjectNode event = JSON.createObjectNode();
    ArrayNode records = event.putArray("Records");
    for (Message message : messages) {
      records.addObject().put("messageId", message.messageId())
          .put("body", message.body());
    }
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    handler.handleRequest(
        new ByteArrayInputStream(JSON.writeValueAsBytes(event)), out, null);
    String response = out.toString(UTF_8);
    Set<String> failed = new HashSet<>();
    for (JsonNode item : JSON.readTree(response).path("batchItemFailures")) {
      failed.add(item.path("itemIdentifier").asText(""));
    }
    for (Message message : messages) {
      if (!failed.contains(message.messageId())) {
        sqs.deleteMessage(DeleteMessageRequest.builder().queueUrl(queueUrl)
            .receiptHandle(message.receiptHandle()).build()).join();
      }
    }
    return response;
  }

  protected final String sweep() {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    sweepHandler().handleRequest(new ByteArrayInputStream(new byte[0]), out,
        null);
    return out.toString(UTF_8);
  }

  /** Um evento, da inbox até a primeira tentativa de envio. */
  protected final DeliveryAttempt deliverOnce(Set<String> allowlist)
      throws IOException {
    sendToInbox(busEvent("evt-" + UUID.randomUUID()));
    invoke(inboxHandler, inboxUrl, drainInbox(1));
    List<Message> messages = drainDeliveries(1);
    invoke(deliveriesHandler(allowlist), deliveriesUrl, messages);
    return DeliveryMessages.decode(messages.get(0).body());
  }

  /** Libera só o receptor local do teste na conferência de destino. */
  protected static Set<String> allowing(FlociReceiver receiver) {
    return Set.of("127.0.0.1:" + receiver.port());
  }

  /**
   * As entregas vencidas num instante bem à frente. Uma entrega que saiu do
   * índice da varredura não aparece aqui.
   */
  protected final List<WebhookDelivery> dueFarAhead(DeliveryAttempt attempt) {
    return deliveries.due(clock.instant().plus(30, ChronoUnit.DAYS), 50)
        .await().atMost(WAIT).stream()
        .filter(due -> due.id().equals(attempt.delivery())).toList();
  }

  protected final WebhookDelivery stateOf(DeliveryAttempt attempt) {
    return storedDeliveries.find(attempt.workspace(), attempt.webhook(),
        attempt.delivery()).await().atMost(WAIT);
  }

  protected final void assertEnvelope(String body) throws IOException {
    assertEquals(List.of(), contracts.refusals(ENVELOPE, JSON.readTree(body)));
  }

  /** A assinatura que o receptor recalcula com o segredo lido da inscrição. */
  protected static String expectedSignature(WebhookSecret secret,
      String messageId, String timestamp, String body) throws Exception {
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.signingKey(), "HmacSHA256"));
    String signed = messageId + "." + timestamp + "." + body;
    return "v1," + Base64.getEncoder()
        .encodeToString(mac.doFinal(signed.getBytes(UTF_8)));
  }

  private String queueUrl(String name) {
    return sqs.getQueueUrl(GetQueueUrlRequest.builder().queueName(name).build())
        .join().queueUrl();
  }

  /**
   * Recebe da fila as mensagens do workspace do teste. As alheias voltam
   * imediatamente, e cada mensagem é contada uma vez.
   */
  private List<Message> drain(String queueUrl, Predicate<String> mine,
      int minimum) {
    List<Message> collected = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    long deadline = System.nanoTime() + WAIT.toNanos();
    while (System.nanoTime() < deadline) {
      List<Message> batch = sqs.receiveMessage(ReceiveMessageRequest.builder()
          .queueUrl(queueUrl).maxNumberOfMessages(10).waitTimeSeconds(1)
          .build()).join().messages();
      int fresh = 0;
      for (Message message : batch) {
        if (!seen.add(message.messageId())) {
          continue;
        }
        fresh++;
        if (mine.test(message.body())) {
          collected.add(message);
        } else {
          sqs.changeMessageVisibility(ChangeMessageVisibilityRequest.builder()
              .queueUrl(queueUrl).receiptHandle(message.receiptHandle())
              .visibilityTimeout(0).build()).join();
        }
      }
      if (fresh == 0 && collected.size() >= minimum) {
        return collected;
      }
    }
    return collected;
  }

  /**
   * WHY: o filtro só vale para a página lida; sem ler todas, o teste do segredo
   * passaria sem ter olhado todos os itens do workspace.
   */
  protected final List<Map<String, AttributeValue>> workspaceItems() {
    ScanRequest request = ScanRequest.builder().tableName(TABLE)
        .consistentRead(true).filterExpression("begins_with(pk, :workspace)")
        .expressionAttributeValues(Map.of(":workspace",
            AttributeValue.fromS("WS#" + workspace.value())))
        .build();
    List<Map<String, AttributeValue>> items = new ArrayList<>();
    dynamo.scanPaginator(request)
        .subscribe(page -> items.addAll(page.items())).join();
    return items;
  }
}
