package dev.processplatform.process.adapters.out.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: o parceiro e a reserva do nome dele, que é por tipo, andam juntos, em
 * transação: criar grava os dois, renomear troca a reserva, e tirar apaga os
 * dois. Alterar e tirar exigem a revisão lida; o parceiro que outro pedido já
 * tirou recusa a remoção como o que mudou, porque a revisão lida não é mais a
 * gravada.
 */
@ApplicationScoped
public class DynamoPartners implements Partners {

  private static final int NAME_ACTION = 1;
  private static final String LISTING = ":listing";
  private static final String NAME_TAKEN = "Outro parceiro do mesmo tipo já"
      + " tem esse nome neste espaço de trabalho.";
  private static final String EXISTS = "O parceiro já existe.";
  private static final String CHANGED = "O parceiro mudou desde a última"
      + " leitura. Recarregue e tente de novo.";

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
  public Uni<Void> add(Partner partner) {
    List<TransactWriteItem> actions = List.of(
        ProcessTable.putAbsent(table, PartnerItems.partner(partner)),
        ProcessTable.putAbsent(table, PartnerItems.reservation(partner)));
    return transactions.write(actions,
        canceled -> nameTakenOr(canceled, ProcessError.conflict(EXISTS)));
  }

  @Override
  public Uni<Void> replace(Partner read, Partner changed) {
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
    return transactions.write(actions, canceled -> nameTakenOr(canceled,
        ProcessError.preconditionFailed(CHANGED)));
  }

  @Override
  public Uni<Void> remove(Partner read) {
    TransactWriteItem partner = TransactWriteItem.builder()
        .delete(delete -> delete.tableName(table)
            .key(ProcessTable.partnerKey(read.workspace(), read.id()))
            .conditionExpression("#revision = :revision")
            .expressionAttributeNames(
                Map.of("#revision", PartnerItems.REVISION))
            .expressionAttributeValues(Map.of(":revision",
                Attributes.number(read.revision()))))
        .build();
    return transactions.write(List.of(partner, deleteReservation(read)),
        canceled -> ProcessError.preconditionFailed(CHANGED));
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
