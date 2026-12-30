package dev.processplatform.run.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.TransactionActions;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: a projeção das execuções na tabela do serviço. Toda gravação passa
 * pelo {@link CommandRecords}, que junta à transação o recibo e a outbox; a
 * gravação junta também os itens dos incidentes que a mudança alcança
 * ({@link IncidentItems}), as inscrições de sinal e de mensagem que mudaram
 * ({@link SignalSubscriptionItems} e {@link MessageSubscriptionItems}) e, na
 * execução filha, o item dela na partição da mãe ({@link ChildItems}).
 */
@ApplicationScoped
public class DynamoRuns implements Runs {

  private static final String EXISTS = "A execução já existe.";
  private static final String CHANGED = "A execução mudou desde a leitura."
      + " Recarregue e tente de novo.";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final CommandRecords records;
  private final MetricLines metrics;
  private final EventMeasures events;

  @Inject
  public DynamoRuns(DynamoDbAsyncClient dynamo, TableName tableName,
      CommandRecords records) {
    this(dynamo, tableName, records, MetricLines.ofThisApplication());
  }

  DynamoRuns(DynamoDbAsyncClient dynamo, TableName tableName,
      CommandRecords records, MetricLines metrics) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.records = records;
    this.metrics = metrics;
    this.events = new EventMeasures(metrics);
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

  /**
   * NOTE: as filhas saem dos itens delas na partição da mãe
   * ({@link ChildItems}), lidos na ordem da chave, com leitura forte.
   */
  @Override
  public Uni<Results> children(WorkspaceId workspace, RunId parent,
      String cursor, int limit) {
    ChildListing reading = new ChildListing(RunTable.run(workspace, parent));
    return Uni.createFrom()
        .deferred(() -> Uni.createFrom().completionStage(
            dynamo.query(reading.query(table, limit, cursor))))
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
    List<TransactWriteItem> aggregate = new ArrayList<>();
    aggregate.add(TransactionActions.putIfAbsent(table, image));
    aggregate.addAll(
        IncidentItems.writes(table, workspace, run, creation.facts()));
    aggregate.addAll(ChildItems.writes(table, workspace, run, image));
    aggregate.addAll(SignalSubscriptionItems.writes(table, workspace, run));
    aggregate.addAll(MessageSubscriptionItems.writes(table, workspace, run));
    return records.commitWhileOpen(aggregate,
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
    List<TransactWriteItem> aggregate = new ArrayList<>();
    aggregate.add(TransactionActions.putOverRevision(table, image,
        run.revision().value()));
    aggregate.addAll(
        IncidentItems.writes(table, workspace, run, change.facts()));
    aggregate.addAll(ChildItems.writes(table, workspace, run, image));
    aggregate.addAll(SignalSubscriptionItems.writes(table, workspace, run));
    aggregate.addAll(MessageSubscriptionItems.writes(table, workspace, run));
    return records.commit(aggregate,
        new CommandRecords.Written(workspace, run.id(), context,
            change.facts(), stored, Outcome.CHANGED, image),
        () -> RunError.conflict(CHANGED))
        .invoke(() -> {
          measureTransitions(change, stored);
          events.count(change.facts());
          RepetitionMeasures.count(metrics, change.facts());
        });
  }

  /**
   * As transições da execução encerrada: as revisões gravadas dela, do início
   * ao encerramento, como a medida {@code RunTransitions} (EMF).
   */
  private void measureTransitions(Change<ProcessRun> change,
      Revision stored) {
    for (RunFact fact : change.facts()) {
      if (fact instanceof RunFact.RunClosed closed) {
        metrics.count(MetricLines.RUN_TRANSITIONS, stored.value(),
            Map.of("cause", closed.cause()));
        return;
      }
    }
  }
}
