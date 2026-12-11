package dev.playground.run.persistence;

import dev.playground.run.core.RunError;
import dev.playground.run.core.domain.model.Change;
import dev.playground.run.core.domain.model.CommandContext;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.Revision;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.Runs;
import dev.playground.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;

/**
 * NOTE: a projeção das execuções na tabela do serviço. Toda gravação passa
 * pelo {@link CommandRecords}, que junta à transação o recibo e a outbox.
 */
@ApplicationScoped
public class DynamoRuns implements Runs {

  private static final String EXISTS = "A execução já existe.";
  private static final String CHANGED = "A execução mudou desde a leitura."
      + " Recarregue e tente de novo.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final CommandRecords records;

  public DynamoRuns(DynamoDbAsyncClient dynamo, TableName tableName,
      CommandRecords records) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.records = records;
  }

  @Override
  public Uni<ProcessRun> find(WorkspaceId workspace, RunId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(RunTable.keyOf(RunTable.run(workspace, id),
            RunTable.RUN_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? RunItem.toRun(response.item())
            : null);
  }

  /**
   * NOTE: a leitura do índice é eventual; o item do índice traz a execução
   * inteira (projeção {@code ALL}), lida sem outra consulta.
   */
  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    RunListing reading = RunListing.of(workspace, listing);
    return Uni.createFrom()
        .deferred(() -> Uni.createFrom().completionStage(dynamo.query(
            reading.query(table, listing.limit(), listing.cursor()))))
        .map(response -> {
          List<ProcessRun> found = new ArrayList<>();
          for (Map<String, AttributeValue> item : response.items()) {
            found.add(RunItem.toRun(item));
          }
          return new Results(found,
              reading.cursorAfter(response.lastEvaluatedKey()));
        });
  }

  /** Grava a execução, que ainda não pode existir. */
  @Override
  public Uni<ProcessRun> create(WorkspaceId workspace,
      Change<ProcessRun> creation, CommandContext context) {
    ProcessRun run = creation.state();
    Revision stored = run.revision().next();
    Map<String, AttributeValue> image = RunItem.of(workspace, run, stored);
    return records.commit(List.of(TransactionActions.putIfAbsent(table, image)),
        new CommandRecords.Written(workspace, run.id(), context,
            creation.facts(), stored, Outcome.CREATED, image),
        () -> RunError.conflict(EXISTS));
  }

  /** Grava a execução inteira, sobre a revisão lida. */
  @Override
  public Uni<ProcessRun> save(WorkspaceId workspace, Change<ProcessRun> change,
      CommandContext context) {
    ProcessRun run = change.state();
    Revision stored = run.revision().next();
    Map<String, AttributeValue> image = RunItem.of(workspace, run, stored);
    return records.commit(
        List.of(TransactionActions.putOverRevision(table, image,
            run.revision().value())),
        new CommandRecords.Written(workspace, run.id(), context,
            change.facts(), stored, Outcome.CHANGED, image),
        () -> RunError.conflict(CHANGED));
  }
}
