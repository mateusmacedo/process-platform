package dev.processplatform.process.adapters.out.persistence;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.ProcessVersion;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.VersionState;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.core.domain.port.out.Versions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: a publicação é uma transação (ADR 0039): o número da última versão
 * na definição (só avança se ainda for o lido e o rascunho corrente ainda for
 * a revisão que vira versão), a versão, a marca da revisão publicada (a mesma
 * revisão nunca vira duas versões) e o recibo da chave. O grafo da versão é o
 * objeto imutável da revisão de origem, lido do bucket.
 *
 * <p>
 * NOTE: cada conexão que a versão usa entra na mesma transação com o item de
 * uso, na partição da conexão, e com a marca {@code inUse} no item dela, que
 * exige a conexão existente no workspace e impede a remoção dela (ADR 0044).
 * São duas ações por conexão, dentro do limite de 100 da transação.
 */
@ApplicationScoped
public class DynamoVersions implements Versions {

  private static final int PUBLISHED_ACTION = 2;
  private static final int FIRST_CONNECTION_ACTION = 3;
  private static final String CHANGED = "O processo mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String ALREADY_PUBLISHED = "Esta revisão já foi"
      + " publicada.";
  private static final String MISSING = "Versão não encontrada.";
  private static final String CONNECTION_GONE = "Uma conexão usada pelo"
      + " processo foi removida. Revise o rascunho e publique de novo.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoTransactions transactions;
  private final DraftDocuments documents;
  private final Clock clock;

  DynamoVersions(DynamoDbAsyncClient dynamo, TableName table,
      DynamoTransactions transactions, DraftDocuments documents,
      Clock clock) {
    this.dynamo = dynamo;
    this.table = table.value();
    this.transactions = transactions;
    this.documents = documents;
    this.clock = clock;
  }

  @Override
  public Uni<StoredVersion> find(WorkspaceId workspace, ProcessId id,
      int number) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ProcessTable.keyOf(ProcessTable.partition(workspace, id),
            ProcessTable.version(number)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .flatMap(response -> response.hasItem()
            ? load(workspace, id, response.item())
            : Uni.createFrom().nullItem());
  }

  @Override
  public Uni<List<VersionSummary>> list(WorkspaceId workspace,
      ProcessId id) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk AND begins_with(sk, :prefix)")
        .expressionAttributeValues(Map.of(":pk",
            Attributes.text(ProcessTable.partition(workspace, id)), ":prefix",
            Attributes.text(ProcessTable.VERSION_PREFIX)))
        .scanIndexForward(false).consistentRead(true).build();
    return ProcessTable.collect(dynamo.queryPaginator(request),
        VersionItems::summary);
  }

  @Override
  public Uni<VersionSummary> publish(ProcessSummary read,
      ProcessDefinition.Published published, DraftRevisionId source,
      Set<ConnectionId> connections, CommandContext context) {
    WorkspaceId workspace = read.workspace();
    ProcessVersion version = published.version();
    Map<String, AttributeValue> versionItem = VersionItems.version(workspace,
        read.id(), version, source);
    Changes pointer = new Changes()
        .set(ProcessItems.LATEST_VERSION, Attributes.number(version.number()))
        .set(ProcessItems.UPDATED_AT, Attributes.instant(version.publishedAt()))
        .require(ProcessItems.LATEST_VERSION,
            Attributes.number(read.definition().latestVersion()))
        .require(ProcessItems.DRAFT_ID, Attributes.text(source.value()));
    List<TransactWriteItem> actions = new ArrayList<>(List.of(
        TransactWriteItem.builder().update(pointer.toUpdate(table,
            ProcessTable.definitionKey(workspace, read.id()))).build(),
        ProcessTable.putAbsent(table, versionItem),
        ProcessTable.putAbsent(table, VersionItems.publishedMark(workspace,
            read.id(), source, version.number()))));
    actions.addAll(usages(read, version.number(), connections));
    int receiptAction = actions.size();
    TransactWriteItem receipt = ReceiptItems.write(table, workspace, context,
        versionItem, clock.instant());
    return transactions
        .writeWithReceipt(actions, receipt, workspace, context,
            canceled -> refusePublication(canceled, receiptAction))
        .map(winner -> winner == null
            ? VersionItems.summary(versionItem)
            : winner.result(VersionSummary.class));
  }

  @Override
  public Uni<Void> deactivate(WorkspaceId workspace, ProcessId id,
      int number) {
    Changes changes = new Changes()
        .set(VersionItems.STATE,
            Attributes.text(VersionState.DEACTIVATED.value()))
        .requireExisting();
    return Uni.createFrom()
        .completionStage(() -> dynamo.updateItem(changes.toRequest(table,
            ProcessTable.keyOf(ProcessTable.partition(workspace, id),
                ProcessTable.version(number)))))
        .replaceWithVoid().onFailure(ConditionalCheckFailedException.class)
        .transform(failure -> ProcessError.notFound(MISSING));
  }

  private Uni<StoredVersion> load(WorkspaceId workspace, ProcessId id,
      Map<String, AttributeValue> item) {
    DraftRevisionId source = VersionItems.source(item);
    return documents.find(workspace, id, source)
        .map(document -> new StoredVersion(
            VersionItems.version(item, document.graph()), source,
            document.json()));
  }

  /**
   * O item de uso e a marca na conexão, para cada conexão da versão, em ordem
   * de id: a mesma publicação monta sempre a mesma transação.
   */
  private List<TransactWriteItem> usages(ProcessSummary read, int number,
      Set<ConnectionId> connections) {
    List<ConnectionId> ordered = new ArrayList<>(connections);
    ordered.sort(Comparator.comparing(ConnectionId::value));
    List<TransactWriteItem> actions = new ArrayList<>();
    for (ConnectionId connection : ordered) {
      actions.add(TransactWriteItem.builder()
          .put(put -> put.tableName(table).item(ConnectionItems.usage(
              read.workspace(), connection, read.id(), number)))
          .build());
      Changes inUse = new Changes()
          .set(ConnectionItems.IN_USE, Attributes.flag(true))
          .requireExisting();
      actions.add(TransactWriteItem.builder().update(inUse.toUpdate(table,
          ProcessTable.connectionKey(read.workspace(), connection))).build());
    }
    return actions;
  }

  private Throwable refusePublication(TransactionCanceledException canceled,
      int receiptAction) {
    if (ProcessTable.refusedAt(canceled, PUBLISHED_ACTION)) {
      return ProcessError.revisionAlreadyPublished(ALREADY_PUBLISHED);
    }
    for (int action = FIRST_CONNECTION_ACTION; action < receiptAction; action++) {
      if (ProcessTable.refusedAt(canceled, action)) {
        return ProcessError.conflict(CONNECTION_GONE);
      }
    }
    return ProcessError.preconditionFailed(CHANGED);
  }
}
