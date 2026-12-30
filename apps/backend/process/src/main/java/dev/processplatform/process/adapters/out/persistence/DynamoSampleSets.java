package dev.processplatform.process.adapters.out.persistence;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.StoredSampleSet;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.SampleSets;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * NOTE: o conjunto, a reserva do nome e o recibo entram na mesma transação. O
 * máximo por processo é contado sobre os conjuntos que ainda valem, porque o
 * TTL apaga o vencido sem avisar; o contador do item de cabeçalho só cresce, e
 * a criação exige que ele siga o lido, para duas ao mesmo tempo não passarem do
 * máximo.
 */
@ApplicationScoped
public class DynamoSampleSets implements SampleSets {

  private static final int NAME_ACTION = 1;
  private static final int COUNTER_ACTION = 2;
  private static final String COUNTER = "created";
  private static final String NAME_TAKEN = "Outro conjunto de exemplo do"
      + " processo já tem esse nome.";
  private static final String LIMIT = "O processo já tem "
      + SampleSet.MAX_PER_PROCESS + " conjuntos de exemplo.";
  private static final String DISPUTED = "Outro conjunto foi guardado ao mesmo"
      + " tempo. Tente de novo.";
  private static final String CHANGED = "O conjunto de exemplo mudou desde a"
      + " última leitura. Recarregue e tente de novo.";
  private static final String EXISTS = "O conjunto de exemplo já existe.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoTransactions transactions;
  private final Clock clock;

  DynamoSampleSets(DynamoDbAsyncClient dynamo, TableName table,
      DynamoTransactions transactions, Clock clock) {
    this.dynamo = dynamo;
    this.table = table.value();
    this.transactions = transactions;
    this.clock = clock;
  }

  @Override
  public Uni<List<SampleSet>> list(WorkspaceId workspace, ProcessId process) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(":pk",
            Attributes.text(ProcessTable.partition(workspace, process)),
            ":prefix", Attributes.text(ProcessTable.SAMPLE_SET_PREFIX)))
        .consistentRead(true).build();
    return ProcessTable
        .collect(dynamo.queryPaginator(request), item -> item)
        .map(items -> items.stream().filter(this::current)
            .map(SampleSetItems::toSet).toList());
  }

  @Override
  public Uni<StoredSampleSet> find(WorkspaceId workspace, ProcessId process,
      SampleSetId id) {
    return read(SampleSetItems.key(workspace, process, id))
        .map(item -> item != null && current(item)
            ? SampleSetItems.toStored(item)
            : null);
  }

  /** WHY: o contador é lido antes da contagem, e não depois. */
  @Override
  public Uni<Void> add(StoredSampleSet added, CommandContext context) {
    SampleSet set = added.set();
    return read(counterKey(set)).flatMap(counter -> list(set.workspace(),
        set.process()).flatMap(found -> {
          if (found.size() >= SampleSet.MAX_PER_PROCESS) {
            throw ProcessError.sampleSetLimitReached(LIMIT);
          }
          return transactions.writeOnceWithoutRevision(creation(added, counter),
              SampleSetItems.summary(set), set.workspace(), context,
              DynamoSampleSets::refuseCreation);
        }));
  }

  @Override
  public Uni<Void> replace(SampleSet read, StoredSampleSet changed,
      CommandContext context) {
    return transactions.writeOnce(change(read, changed),
        SampleSetItems.summary(changed.set()), read.workspace(), context,
        DynamoSampleSets::refuseChange);
  }

  @Override
  public Uni<Void> remove(SampleSet read, CommandContext context) {
    TransactWriteItem set = TransactWriteItem.builder()
        .delete(delete -> delete.tableName(table)
            .key(SampleSetItems.key(read.workspace(), read.process(),
                read.id()))
            .conditionExpression("#revision = :revision")
            .expressionAttributeNames(
                Map.of("#revision", SampleSetItems.REVISION))
            .expressionAttributeValues(
                Map.of(":revision", Attributes.number(read.revision()))))
        .build();
    return transactions.writeOnce(List.of(set, release(read)), Map.of(),
        read.workspace(), context, DynamoSampleSets::refuseChange);
  }

  private Uni<Map<String, AttributeValue>> read(
      Map<String, AttributeValue> key) {
    GetItemRequest request = GetItemRequest.builder().tableName(table).key(key)
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem() ? response.item() : null);
  }

  private boolean current(Map<String, AttributeValue> item) {
    return !ReceiptItems.expired(item, clock.instant());
  }

  private static Map<String, AttributeValue> counterKey(SampleSet set) {
    return ProcessTable.keyOf(
        ProcessTable.partition(set.workspace(), set.process()),
        ProcessTable.SAMPLE_SETS_SORT_KEY);
  }

  private List<TransactWriteItem> creation(StoredSampleSet added,
      Map<String, AttributeValue> counter) {
    return List.of(
        ProcessTable.putAbsent(table, SampleSetItems.stored(added)),
        reserve(added.set()),
        TransactWriteItem.builder().update(count(added.set(), counter))
            .build());
  }

  private Update count(SampleSet set, Map<String, AttributeValue> counter) {
    long read = counter == null
        ? 0
        : Attributes.number(counter, COUNTER);
    Changes changes = new Changes().set(COUNTER, Attributes.number(read + 1));
    if (counter != null) {
      changes.require(COUNTER, Attributes.number(read));
      return changes.toUpdate(table, counterKey(set));
    }
    return changes.toUpdate(table, counterKey(set)).toBuilder()
        .conditionExpression("attribute_not_exists(pk)").build();
  }

  private List<TransactWriteItem> change(SampleSet read,
      StoredSampleSet changed) {
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(TransactWriteItem.builder()
        .put(put -> put.tableName(table)
            .item(SampleSetItems.stored(changed))
            .conditionExpression("#revision = :revision")
            .expressionAttributeNames(
                Map.of("#revision", SampleSetItems.REVISION))
            .expressionAttributeValues(
                Map.of(":revision", Attributes.number(read.revision()))))
        .build());
    actions.add(reserve(changed.set()));
    if (!read.nameKey().equals(changed.set().nameKey())) {
      actions.add(release(read));
    }
    return actions;
  }

  /** NOTE: a reserva vencida, ou a do próprio conjunto, pode ser regravada. */
  private TransactWriteItem reserve(SampleSet set) {
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table)
            .item(SampleSetItems.reservation(set))
            .conditionExpression("attribute_not_exists(pk)"
                + " OR #expiresAt <= :now OR #id = :id")
            .expressionAttributeNames(Map.of("#expiresAt",
                ReceiptItems.EXPIRES_AT, "#id", SampleSetItems.ID))
            .expressionAttributeValues(Map.of(":now",
                Attributes.number(clock.instant().getEpochSecond()), ":id",
                Attributes.text(set.id().value()))))
        .build();
  }

  private TransactWriteItem release(SampleSet read) {
    return TransactWriteItem.builder()
        .delete(delete -> delete.tableName(table)
            .key(SampleSetItems.nameKey(read.workspace(), read.process(),
                read.nameKey())))
        .build();
  }

  private static Throwable refuseCreation(
      TransactionCanceledException canceled) {
    if (ProcessTable.refusedAt(canceled, NAME_ACTION)) {
      return ProcessError.sampleSetNameTaken(NAME_TAKEN);
    }
    return ProcessError.conflict(
        ProcessTable.refusedAt(canceled, COUNTER_ACTION) ? DISPUTED : EXISTS);
  }

  private static Throwable refuseChange(
      TransactionCanceledException canceled) {
    return ProcessTable.refusedAt(canceled, NAME_ACTION)
        ? ProcessError.sampleSetNameTaken(NAME_TAKEN)
        : ProcessError.preconditionFailed(CHANGED);
  }
}
