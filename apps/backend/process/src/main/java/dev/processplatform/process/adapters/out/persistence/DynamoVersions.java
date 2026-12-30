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
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.ProcessVersion;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.ValidationIssue;
import dev.processplatform.process.core.domain.model.VersionState;
import dev.processplatform.process.core.domain.model.VersionSummary;
import dev.processplatform.process.core.domain.model.VersionUses;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.DraftDocuments;
import dev.processplatform.process.core.domain.port.out.Versions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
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
 * exige a conexão existente no workspace e impede a remoção dela (ADR 0044). O
 * parceiro que a colaboração cita entra do mesmo jeito (ADR 0059). São duas
 * ações por conexão e por parceiro, e a versão que passa do limite de ações da
 * transação é recusada antes da gravação.
 */
@ApplicationScoped
public class DynamoVersions implements Versions {

  private static final int PUBLISHED_ACTION = 2;
  private static final int FIRST_USAGE_ACTION = 3;
  private static final int ACTIONS_PER_USE = 2;
  private static final int MAX_ACTIONS = 100;
  private static final int MAX_USES = (MAX_ACTIONS - FIRST_USAGE_ACTION - 1)
      / ACTIONS_PER_USE;
  private static final String CHANGED = "O processo mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String ALREADY_PUBLISHED = "Esta revisão já foi"
      + " publicada.";
  private static final String MISSING = "Versão não encontrada.";
  private static final String CONNECTION_GONE = "Uma conexão usada pelo"
      + " processo foi removida. Revise o rascunho e publique de novo.";
  private static final String PARTNER_GONE = "Um parceiro citado na"
      + " colaboração do processo foi removido. Revise o rascunho e publique de"
      + " novo.";
  private static final String TOO_MANY_USES = "O processo usa mais de "
      + MAX_USES + " conexões e parceiros, o máximo de uma versão.";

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
      VersionUses uses, CommandContext context) {
    if (uses.connections().size() + uses.partners().size() > MAX_USES) {
      return Uni.createFrom().failure(ProcessError.invalidGraph(TOO_MANY_USES,
          List.of(ValidationIssue.ofProcess("version-uses-limit",
              TOO_MANY_USES))));
    }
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
    actions.addAll(connectionUsages(read, version.number(),
        uses.connections()));
    int firstPartnerAction = actions.size();
    actions.addAll(partnerUsages(read, version.number(), uses.partners()));
    int receiptAction = actions.size();
    TransactWriteItem receipt = ReceiptItems.write(table, workspace, context,
        versionItem, clock.instant());
    return transactions
        .writeWithReceipt(actions, receipt, workspace, context,
            canceled -> refusePublication(canceled, firstPartnerAction,
                receiptAction))
        .map(winner -> winner == null
            ? VersionItems.summary(versionItem)
            : winner.result(VersionSummary.class));
  }

  @Override
  public Uni<Void> deactivate(WorkspaceId workspace, ProcessId id, int number,
      CommandContext context) {
    TransactWriteItem state = TransactWriteItem.builder()
        .update(deactivation().toUpdate(table,
            versionKey(workspace, id, number)))
        .build();
    return transactions.writeOnceWithoutRevision(List.of(state), Map.of(),
        workspace, context,
        canceled -> ProcessError.notFound(MISSING));
  }

  private static Changes deactivation() {
    return new Changes()
        .set(VersionItems.STATE,
            Attributes.text(VersionState.DEACTIVATED.value()))
        .requireExisting();
  }

  private static Map<String, AttributeValue> versionKey(WorkspaceId workspace,
      ProcessId id, int number) {
    return ProcessTable.keyOf(ProcessTable.partition(workspace, id),
        ProcessTable.version(number));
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
  private List<TransactWriteItem> connectionUsages(ProcessSummary read,
      int number, Set<ConnectionId> connections) {
    List<ConnectionId> ordered = new ArrayList<>(connections);
    ordered.sort(Comparator.comparing(ConnectionId::value));
    List<TransactWriteItem> actions = new ArrayList<>();
    for (ConnectionId connection : ordered) {
      actions.add(put(ConnectionItems.usage(read.workspace(), connection,
          read.id(), number)));
      actions.add(markInUse(ConnectionItems.IN_USE,
          ProcessTable.connectionKey(read.workspace(), connection)));
    }
    return actions;
  }

  /** O mesmo par de ações, para cada parceiro da versão, em ordem de id. */
  private List<TransactWriteItem> partnerUsages(ProcessSummary read,
      int number, Set<PartnerId> partners) {
    List<PartnerId> ordered = new ArrayList<>(partners);
    ordered.sort(Comparator.comparing(PartnerId::value));
    List<TransactWriteItem> actions = new ArrayList<>();
    for (PartnerId partner : ordered) {
      actions.add(put(PartnerUsageItems.usage(read.workspace(), partner,
          read.id(), number)));
      actions.add(markInUse(PartnerUsageItems.IN_USE,
          ProcessTable.partnerKey(read.workspace(), partner)));
    }
    return actions;
  }

  private TransactWriteItem put(Map<String, AttributeValue> item) {
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table).item(item)).build();
  }

  private TransactWriteItem markInUse(String attribute,
      Map<String, AttributeValue> key) {
    Changes inUse = new Changes().set(attribute, Attributes.flag(true))
        .requireExisting();
    return TransactWriteItem.builder().update(inUse.toUpdate(table, key))
        .build();
  }

  private static Throwable refusePublication(
      TransactionCanceledException canceled, int firstPartnerAction,
      int receiptAction) {
    if (ProcessTable.refusedAt(canceled, PUBLISHED_ACTION)) {
      return ProcessError.revisionAlreadyPublished(ALREADY_PUBLISHED);
    }
    if (refusedWithin(canceled, FIRST_USAGE_ACTION, firstPartnerAction)) {
      return ProcessError.conflict(CONNECTION_GONE);
    }
    if (refusedWithin(canceled, firstPartnerAction, receiptAction)) {
      return ProcessError.conflict(PARTNER_GONE);
    }
    return ProcessError.preconditionFailed(CHANGED);
  }

  private static boolean refusedWithin(TransactionCanceledException canceled,
      int first, int end) {
    for (int action = first; action < end; action++) {
      if (ProcessTable.refusedAt(canceled, action)) {
        return true;
      }
    }
    return false;
  }
}
