package dev.processplatform.process.adapters.out.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.PartnerUse;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.ReturnValuesOnConditionCheckFailure;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o parceiro e a reserva do nome dele, que é por tipo, andam juntos, em
 * transação: criar grava os dois, renomear troca a reserva, e tirar apaga os
 * dois. Alterar e tirar exigem a revisão lida; o parceiro que outro pedido já
 * tirou recusa a remoção como o que mudou, porque a revisão lida não é mais a
 * gravada. Tirar exige também que nenhuma versão publicada o cite, pela marca
 * que a publicação grava nele (ADR 0059).
 */
@ApplicationScoped
public class DynamoPartners implements Partners {

  private static final int PARTNER_ACTION = 0;
  private static final int NAME_ACTION = 1;
  private static final String LISTING = ":listing";
  private static final String NAME_TAKEN = "Outro parceiro do mesmo tipo já"
      + " tem esse nome neste espaço de trabalho.";
  private static final String EXISTS = "O parceiro já existe.";
  private static final String CHANGED = "O parceiro mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String IN_USE = "Uma versão publicada de processo cita"
      + " este parceiro, e por isso ele não pode sair.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoTransactions transactions;

  DynamoPartners(DynamoDbAsyncClient dynamo, TableName table,
      DynamoTransactions transactions) {
    this.dynamo = dynamo;
    this.table = table.value();
    this.transactions = transactions;
  }

  @Override
  public Uni<List<Partner>> list(WorkspaceId workspace) {
    return query("gsi1pk = :listing", Map.of(LISTING, listing(workspace)));
  }

  @Override
  public Uni<List<Partner>> list(WorkspaceId workspace, PartnerType type) {
    return query("gsi1pk = :listing AND begins_with(gsi1sk, :type)",
        Map.of(LISTING, listing(workspace), ":type",
            Attributes.text(ProcessTable.partnersOf(type))));
  }

  @Override
  public Uni<Partner> find(WorkspaceId workspace, PartnerId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ProcessTable.partnerKey(workspace, id)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? PartnerItems.partner(response.item())
            : null);
  }

  @Override
  public Uni<List<PartnerUse>> uses(WorkspaceId workspace, PartnerId id) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(":pk",
            Attributes.text(ProcessTable.partner(workspace, id)), ":prefix",
            Attributes.text(ProcessTable.usages())))
        .consistentRead(true).build();
    return ProcessTable.collect(dynamo.queryPaginator(request),
        PartnerUsageItems::use);
  }

  @Override
  public Uni<Void> add(Partner partner, CommandContext context) {
    return transactions.writeOnceWithoutRevision(creation(partner),
        PartnerItems.partner(partner), partner.workspace(), context,
        DynamoPartners::refuseCreation);
  }

  @Override
  public Uni<Void> replace(Partner read, Partner changed,
      CommandContext context) {
    return transactions.writeOnce(change(read, changed),
        PartnerItems.partner(changed), read.workspace(), context,
        DynamoPartners::refuseChange);
  }

  @Override
  public Uni<Void> remove(Partner read, CommandContext context) {
    return transactions.writeOnce(removal(read), Map.of(), read.workspace(),
        context, canceled -> refuseRemoval(read, canceled));
  }

  private List<TransactWriteItem> removal(Partner read) {
    TransactWriteItem partner = TransactWriteItem.builder()
        .delete(delete -> delete.tableName(table)
            .key(ProcessTable.partnerKey(read.workspace(), read.id()))
            .conditionExpression(
                "#revision = :revision AND attribute_not_exists(#inUse)")
            .expressionAttributeNames(Map.of("#revision",
                PartnerItems.REVISION, "#inUse", PartnerUsageItems.IN_USE))
            .expressionAttributeValues(Map.of(":revision",
                Attributes.number(read.revision())))
            .returnValuesOnConditionCheckFailure(
                ReturnValuesOnConditionCheckFailure.ALL_OLD))
        .build();
    return List.of(partner, deleteReservation(read));
  }

  private static Throwable refuseRemoval(Partner read,
      TransactionCanceledException canceled) {
    return isUnchangedAndInUse(read, canceled)
        ? ProcessError.partnerInUse(IN_USE)
        : ProcessError.preconditionFailed(CHANGED);
  }

  private List<TransactWriteItem> creation(Partner partner) {
    return List.of(
        ProcessTable.putAbsent(table, PartnerItems.partner(partner)),
        ProcessTable.putAbsent(table, PartnerItems.reservation(partner)));
  }

  private List<TransactWriteItem> change(Partner read, Partner changed) {
    Changes changes = new Changes().require(PartnerItems.REVISION,
        Attributes.number(read.revision()));
    PartnerItems.changeable(changed).forEach(changes::set);
    PartnerItems.absent(changed).forEach(changes::remove);
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(TransactWriteItem.builder().update(changes.toUpdate(table,
        ProcessTable.partnerKey(read.workspace(), read.id()))).build());
    if (!read.nameKey().equals(changed.nameKey())) {
      actions.add(ProcessTable.putAbsent(table,
          PartnerItems.reservation(changed)));
      actions.add(deleteReservation(read));
    }
    return actions;
  }

  private static Throwable refuseCreation(
      TransactionCanceledException canceled) {
    return nameTakenOr(canceled, ProcessError.conflict(EXISTS));
  }

  private static Throwable refuseChange(
      TransactionCanceledException canceled) {
    return nameTakenOr(canceled, ProcessError.preconditionFailed(CHANGED));
  }

  /**
   * WHY: o motivo sai do item que a própria transação viu e devolveu na recusa,
   * e não de outra leitura: entre as duas, uma publicação ou uma alteração
   * trocaria a resposta. O parceiro que saiu ou mudou de revisão foi alterado
   * depois da leitura; o que segue igual e com a marca está em uso.
   */
  private static boolean isUnchangedAndInUse(Partner read,
      TransactionCanceledException canceled) {
    if (!ProcessTable.refusedAt(canceled, PARTNER_ACTION)) {
      return false;
    }
    Map<String, AttributeValue> stored = canceled.cancellationReasons()
        .get(PARTNER_ACTION).item();
    return stored.containsKey(PartnerUsageItems.IN_USE)
        && Attributes.number(stored, PartnerItems.REVISION) == read.revision();
  }

  private Uni<List<Partner>> query(String condition,
      Map<String, AttributeValue> values) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .indexName(ProcessTable.BY_NAME_INDEX)
        .keyConditionExpression(condition).expressionAttributeValues(values)
        .build();
    return ProcessTable.collect(dynamo.queryPaginator(request),
        PartnerItems::partner);
  }

  private static AttributeValue listing(WorkspaceId workspace) {
    return Attributes.text(ProcessTable.partnerListing(workspace));
  }

  private TransactWriteItem deleteReservation(Partner read) {
    return TransactWriteItem.builder().delete(delete -> delete
        .tableName(table).key(PartnerItems.reservationKey(read))).build();
  }

  private static ProcessError nameTakenOr(
      TransactionCanceledException canceled, ProcessError other) {
    return ProcessTable.refusedAt(canceled, NAME_ACTION)
        ? ProcessError.conflict(NAME_TAKEN)
        : other;
  }
}
