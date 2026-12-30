package dev.processplatform.process.adapters.out.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Connections;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: a conexão e a reserva do nome dela andam juntas, em transação: criar
 * grava as duas, renomear troca a reserva, e tirar apaga as duas. Alterar e
 * tirar exigem a revisão lida; a remoção exige também que a conexão não tenha
 * {@code inUse}, a marca que a publicação grava com o índice de uso (ADR
 * 0044), e a recusa dela é explicada por uma leitura, porque a transação só
 * diz que a condição falhou.
 */
@ApplicationScoped
public class DynamoConnections implements Connections {

  private static final int NAME_ACTION = 1;
  private static final String NAME_TAKEN = "Outra conexão do espaço de"
      + " trabalho já tem esse nome.";
  private static final String EXISTS = "A conexão já existe.";
  private static final String CHANGED = "A conexão mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final String IN_USE = "Uma versão publicada de processo usa"
      + " esta conexão, e por isso ela não pode sair.";
  private static final String MISSING = "Conexão não encontrada.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final DynamoTransactions transactions;

  DynamoConnections(DynamoDbAsyncClient dynamo, TableName table,
      DynamoTransactions transactions) {
    this.dynamo = dynamo;
    this.table = table.value();
    this.transactions = transactions;
  }

  @Override
  public Uni<List<Connection>> list(WorkspaceId workspace) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .indexName(ProcessTable.BY_NAME_INDEX)
        .keyConditionExpression("gsi1pk = :listing")
        .expressionAttributeValues(Map.of(":listing",
            Attributes.text(ProcessTable.connectionListing(workspace))))
        .build();
    return ProcessTable.collect(dynamo.queryPaginator(request),
        ConnectionItems::connection);
  }

  @Override
  public Uni<Connection> find(WorkspaceId workspace, ConnectionId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ProcessTable.connectionKey(workspace, id)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? ConnectionItems.connection(response.item())
            : null);
  }

  @Override
  public Uni<Void> add(Connection connection, CommandContext context) {
    return transactions.writeOnceWithoutRevision(creation(connection),
        ConnectionItems.connection(connection), connection.workspace(),
        context, DynamoConnections::refuseCreation);
  }

  @Override
  public Uni<Void> replace(Connection read, Connection changed,
      CommandContext context) {
    return transactions.writeOnce(change(read, changed),
        ConnectionItems.connection(changed), read.workspace(), context,
        DynamoConnections::refuseChange);
  }

  @Override
  public Uni<Void> remove(Connection read, CommandContext context) {
    return explaining(read, transactions.writeOnce(removal(read), Map.of(),
        read.workspace(), context, RefusedRemoval::new));
  }

  private Uni<Void> explaining(Connection read, Uni<Void> removing) {
    return removing.onFailure(RefusedRemoval.class)
        .recoverWithUni(refused -> explainRefusal(read));
  }

  private List<TransactWriteItem> removal(Connection read) {
    TransactWriteItem connection = TransactWriteItem.builder()
        .delete(delete -> delete.tableName(table)
            .key(ProcessTable.connectionKey(read.workspace(), read.id()))
            .conditionExpression("attribute_exists(pk)"
                + " AND #revision = :revision AND attribute_not_exists(#inUse)")
            .expressionAttributeNames(Map.of("#revision",
                ConnectionItems.REVISION, "#inUse", ConnectionItems.IN_USE))
            .expressionAttributeValues(Map.of(":revision",
                Attributes.number(read.revision()))))
        .build();
    return List.of(connection, deleteReservation(read));
  }

  private List<TransactWriteItem> creation(Connection connection) {
    return List.of(
        ProcessTable.putAbsent(table, ConnectionItems.connection(connection)),
        ProcessTable.putAbsent(table, ConnectionItems.reservation(connection)));
  }

  private List<TransactWriteItem> change(Connection read, Connection changed) {
    Changes changes = new Changes().require(ConnectionItems.REVISION,
        Attributes.number(read.revision()));
    ConnectionItems.changeable(changed).forEach(changes::set);
    ConnectionItems.absent(changed).forEach(changes::remove);
    List<TransactWriteItem> actions = new ArrayList<>();
    actions.add(TransactWriteItem.builder().update(changes.toUpdate(table,
        ProcessTable.connectionKey(read.workspace(), read.id()))).build());
    if (!read.nameKey().equals(changed.nameKey())) {
      actions.add(ProcessTable.putAbsent(table,
          ConnectionItems.reservation(changed)));
      actions.add(deleteReservation(read));
    }
    return actions;
  }

  private static Throwable refuseCreation(
      TransactionCanceledException canceled) {
    return ProcessTable.refusedAt(canceled, NAME_ACTION)
        ? ProcessError.connectionNameTaken(NAME_TAKEN)
        : ProcessError.conflict(EXISTS);
  }

  private static Throwable refuseChange(
      TransactionCanceledException canceled) {
    return ProcessTable.refusedAt(canceled, NAME_ACTION)
        ? ProcessError.connectionNameTaken(NAME_TAKEN)
        : ProcessError.preconditionFailed(CHANGED);
  }

  private TransactWriteItem deleteReservation(Connection read) {
    return TransactWriteItem.builder()
        .delete(delete -> delete.tableName(table)
            .key(ProcessTable.keyOf(
                ProcessTable.connectionName(read.workspace(), read.nameKey()),
                ProcessTable.NAME_SORT_KEY)))
        .build();
  }

  /**
   * A conexão que não existe mais saiu em outro pedido; a que mudou de revisão
   * foi alterada depois da leitura; a que segue igual não saiu porque está em
   * uso.
   */
  private Uni<Void> explainRefusal(Connection read) {
    return find(read.workspace(), read.id())
        .flatMap(found -> Uni.createFrom().<Void>failure(refusalOf(read,
            found)));
  }

  private static ProcessError refusalOf(Connection read, Connection found) {
    if (found == null) {
      return ProcessError.connectionNotFound(MISSING);
    }
    if (found.revision() != read.revision()) {
      return ProcessError.preconditionFailed(CHANGED);
    }
    return ProcessError.connectionInUse(IN_USE);
  }

  /** A condição da remoção falhou; {@link #explainRefusal} diz qual. */
  private static final class RefusedRemoval extends RuntimeException {

    private static final long serialVersionUID = 1L;

    RefusedRemoval(TransactionCanceledException canceled) {
      super(canceled);
    }
  }
}
