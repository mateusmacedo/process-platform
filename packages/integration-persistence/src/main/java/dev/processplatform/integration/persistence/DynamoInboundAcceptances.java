package dev.processplatform.integration.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.InboundIntake;
import dev.processplatform.integration.core.domain.model.InboundMessage;
import dev.processplatform.integration.core.domain.port.out.InboundAcceptances;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.Messages;
import dev.processplatform.outbox.OutboxEvent;
import dev.processplatform.outbox.OutboxItem;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * A aceitação de uma mensagem de entrada: a outbox, a recepção e a chave do
 * remetente numa transação do DynamoDB (ADR 0032).
 *
 * <p>
 * WHY: a chave do remetente é a ação de índice dois. A repetição da mesma chave
 * cai nela ou na outbox (o id é determinístico), a transação volta cancelada e
 * a
 * leitura devolve o recibo gravado, sem gravar outra recepção.
 */
@ApplicationScoped
public class DynamoInboundAcceptances implements InboundAcceptances {

  static final int OUTBOX_ACTION = 0;
  static final int ACCEPTANCE_ACTION = 2;
  static final String ACTOR = "integration";
  static final String ORIGIN = "integration";
  static final long AGGREGATE_VERSION = 1L;
  static final String RESOURCE_TYPE = "integration";
  static final String ACCEPTANCE_TYPE = "inbound-acceptance";
  private static final Logger LOG = Logger
      .getLogger(DynamoInboundAcceptances.class);

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;

  public DynamoInboundAcceptances(DynamoDbAsyncClient dynamo,
      TableName table) {
    this.dynamo = dynamo;
    this.table = table;
  }

  /**
   * WHY: o instante da recepção é o da aceitação; a outbox, a chave e o recibo
   * carregam o mesmo, para a resposta e a tela dizerem a mesma hora.
   */
  @Override
  public Uni<InboundAcceptance> accept(InboundIntake intake) {
    Instant now = intake.reception().receivedAt();
    TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
        .transactItems(actions(intake, now)).build();
    return Uni.createFrom()
        .completionStage(() -> dynamo.transactWriteItems(request))
        .map(done -> new InboundAcceptance(intake.message().eventId(), now))
        .onFailure(TransactionCanceledException.class)
        .recoverWithUni(failure -> settle(failure, intake));
  }

  private List<TransactWriteItem> actions(InboundIntake intake, Instant now) {
    String tableName = table.value();
    String partition = IntegrationTable.receptionPartition(
        intake.workspace(), intake.integration());
    InboundMessage message = intake.message();
    OutboxEvent event = new OutboxEvent(message.eventId(), message.type(),
        message.workspace().value(), message.aggregateId(), AGGREGATE_VERSION,
        ACTOR, message.requestId(), message.requestId(), ORIGIN,
        IntegrationTable.instant(message.occurredAt()), bodyText(message));
    Map<String, AttributeValue> outbox = OutboxItem.of(
        intake.workspace().value(), event, now,
        now.plus(IntegrationTable.ACCEPTANCE_RETENTION), Messages.withSchemas(),
        new ChangeLog.Entry(RESOURCE_TYPE, ChangeLog.Scope.NONE));
    String receptionSort = IntegrationTable.receptionSort(
        intake.reception().receivedAt(), message.eventId());
    return List.of(
        TransactionActions.putIfAbsent(tableName, outbox),
        TransactionActions.putIfAbsent(tableName, InboundItems.reception(
            partition, receptionSort, intake.reception())),
        TransactionActions.putIfAbsent(tableName,
            acceptance(partition, intake, now)));
  }

  private Map<String, AttributeValue> acceptance(String partition,
      InboundIntake intake, Instant now) {
    return Map.of(
        IntegrationTable.PARTITION, IntegrationTable.text(partition),
        IntegrationTable.SORT, IntegrationTable.text(
            IntegrationTable.acceptanceSort(intake.senderKey())),
        InboundItems.TYPE, IntegrationTable.text(ACCEPTANCE_TYPE),
        "messageId", IntegrationTable.text(intake.message().eventId()),
        "receivedAt", IntegrationTable.text(
            IntegrationTable.instant(intake.reception().receivedAt())),
        "fingerprint", IntegrationTable.text(intake.fingerprint()),
        IntegrationTable.TTL, IntegrationTable.number(now.plus(
            IntegrationTable.ACCEPTANCE_RETENTION).getEpochSecond()));
  }

  /**
   * WHY: a repetição com a mesma carga devolve o recibo gravado; outra carga com
   * a mesma chave é recusada como na Idempotency-Key do ADR 0032. Sem recibo
   * (a outra transação ainda não terminou), a falha sobe para quem chamou tentar
   * de novo.
   */
  private Uni<InboundAcceptance> settle(TransactionCanceledException canceled,
      InboundIntake intake) {
    if (!TransactionActions.refusedAt(canceled, ACCEPTANCE_ACTION)
        && !TransactionActions.refusedAt(canceled, OUTBOX_ACTION)) {
      return Uni.createFrom().failure(canceled);
    }
    String partition = IntegrationTable.receptionPartition(
        intake.workspace(), intake.integration());
    GetItemRequest read = GetItemRequest.builder().tableName(table.value())
        .key(IntegrationTable.key(partition,
            IntegrationTable.acceptanceSort(intake.senderKey())))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(read))
        .map(response -> answer(response, intake, canceled))
        .invoke(receipt -> logRepeated(intake, receipt.messageId()));
  }

  /**
   * WHY: o pedido repetido tem outra correlação e não grava nada; a linha é o
   * que o liga ao evento do primeiro. A chave do remetente fica fora dela.
   */
  private static void logRepeated(InboundIntake intake, String eventId) {
    InboundMessage message = intake.message();
    LogContext.during(
        Map.of(LogContext.WORKSPACE_ID, intake.workspace().value(),
            LogContext.OPERATION_ID, message.requestId()),
        () -> LOG.infof("Evento externo repetido; nada foi gravado:"
            + " integração=%s tipo=%s eventId=%s",
            intake.integration().value(), message.type(), eventId));
  }

  private static InboundAcceptance answer(GetItemResponse response,
      InboundIntake intake, TransactionCanceledException canceled) {
    if (!response.hasItem() || response.item().isEmpty()) {
      throw canceled;
    }
    Map<String, AttributeValue> item = response.item();
    if (!intake.fingerprint().equals(item.get("fingerprint").s())) {
      throw IntegrationError.idempotencyKeyReused();
    }
    return new InboundAcceptance(item.get("messageId").s(),
        Instant.parse(item.get("receivedAt").s()));
  }

  private static String bodyText(InboundMessage message) {
    return JsonText.object(message.body(), message.values());
  }
}
