package dev.processplatform.task.persistence;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.TransactionActions;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.port.out.Tasks;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

/**
 * NOTE: as tarefas na tabela do serviço. Toda gravação passa pelo
 * {@link CommandRecords}, que junta à transação o recibo e a outbox; o
 * {@code ofRun} lê o índice da execução com leitura forte e depois cada
 * tarefa, uma de cada vez. O registro do controle da execução fica na
 * partição dela.
 */
@ApplicationScoped
public class DynamoTasks implements Tasks {

  private static final String EXISTS = "A tarefa já existe.";
  private static final String CHANGED = "A tarefa mudou desde a leitura."
      + " Recarregue e tente de novo.";
  private static final String RUN_CHANGED = "O controle da execução mudou"
      + " desde a leitura. Recarregue e tente de novo.";

  /**
   * WHY: a caixa de quem tem muitos papéis lê uma partição por papel; o
   * limite evita abrir todas as leituras de uma vez.
   */
  static final int PARTITION_READS = 4;

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final CommandRecords records;
  private final MetricLines metrics;

  @Inject
  public DynamoTasks(DynamoDbAsyncClient dynamo, TableName tableName,
      CommandRecords records) {
    this(dynamo, tableName, records, MetricLines.ofThisApplication());
  }

  DynamoTasks(DynamoDbAsyncClient dynamo, TableName tableName,
      CommandRecords records, MetricLines metrics) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.records = records;
    this.metrics = metrics;
  }

  @Override
  public Uni<HumanTask> find(WorkspaceId workspace, TaskId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(TaskTable.keyOf(TaskTable.task(workspace, id),
            TaskTable.TASK_SORT_KEY))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? TaskItem.toTask(response.item())
            : null);
  }

  @Override
  public Uni<List<HumanTask>> ofRun(WorkspaceId workspace, RunId run) {
    return idsOf(workspace, run).onItem()
        .transformToMulti(ids -> Multi.createFrom().iterable(ids)).onItem()
        .transformToUniAndConcatenate(id -> find(workspace, id)).collect()
        .asList();
  }

  @Override
  public Uni<RunStatus> runStatus(WorkspaceId workspace, RunId run) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(RunStatusItem.keyOf(workspace, run)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? RunStatusItem.toStatus(response.item())
            : RunStatus.unknown(run));
  }

  @Override
  public Uni<RunStatus> saveRunStatus(WorkspaceId workspace, RunStatus status,
      CommandContext context) {
    return records.commitRunStatus(workspace, status, context,
        () -> TaskError.conflict(RUN_CHANGED));
  }

  /**
   * Grava a tarefa, que ainda não pode existir, o item que a põe na partição
   * da execução e a guarda do controle da execução lido.
   */
  @Override
  public Uni<HumanTask> create(WorkspaceId workspace,
      Change<HumanTask> creation, RunStatus runSeen, CommandContext context) {
    HumanTask task = creation.state();
    Revision stored = task.revision().next();
    Map<String, AttributeValue> image = TaskItem.of(workspace, task, stored);
    return records.commit(
        List.of(TransactionActions.putIfAbsent(table, image),
            TaskTable.put(table, TaskItem.inRun(workspace, task))),
        new CommandRecords.Written(workspace, task.id(), context,
            creation.facts(), stored, Outcome.CREATED, image),
        List.of(unchanged(workspace, runSeen)),
        () -> TaskError.conflict(EXISTS));
  }

  /**
   * WHY: a guarda regrava o registro lido, sem mudança, com a condição da
   * revisão lida, e não usa uma {@code ConditionCheck}: a função só grava a
   * tabela com Put com condição (a role não tem {@code ConditionCheckItem}).
   * Sem registro, ela grava o de nenhum controle, na revisão zero.
   */
  private CommandRecords.Guard unchanged(WorkspaceId workspace,
      RunStatus runSeen) {
    return new CommandRecords.Guard(
        RunStatusItem.putOverRevision(table,
            RunStatusItem.of(workspace, runSeen, runSeen.revision()),
            runSeen.revision()),
        () -> TaskError.conflict(RUN_CHANGED));
  }

  /** Grava a tarefa inteira, sobre a revisão lida. */
  @Override
  public Uni<HumanTask> save(WorkspaceId workspace, Change<HumanTask> change,
      CommandContext context) {
    HumanTask task = change.state();
    Revision stored = task.revision().next();
    Map<String, AttributeValue> image = TaskItem.of(workspace, task, stored);
    return records.commit(
        List.of(TransactionActions.putOverRevision(table, image,
            task.revision().value())),
        new CommandRecords.Written(workspace, task.id(), context,
            change.facts(), stored, Outcome.CHANGED, image),
        () -> TaskError.conflict(CHANGED))
        .invoke(() -> measureWait(change));
  }

  /**
   * A espera humana da tarefa decidida: da abertura até a decisão, como a
   * medida {@code HumanWaitTime} (EMF).
   */
  private void measureWait(Change<HumanTask> change) {
    if (!decides(change)) {
      return;
    }
    HumanTask task = change.state();
    task.decided().ifPresent(decided -> metrics.milliseconds(
        MetricLines.HUMAN_WAIT_TIME,
        Duration.between(task.openedAt(), decided.at()),
        Map.of("stepKind", task.form().kind().name())));
  }

  private static boolean decides(Change<HumanTask> change) {
    for (TaskFact fact : change.facts()) {
      if (fact instanceof TaskFact.TaskDecided) {
        return true;
      }
    }
    return false;
  }

  /**
   * Lê uma página do índice das tarefas do workspace ou do quadro; o índice
   * projeta o item inteiro, então a página não lê cada tarefa de novo.
   */
  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    TaskListing reading = TaskListing.of(workspace, listing);
    return Uni.createFrom()
        .deferred(() -> Uni.createFrom().completionStage(dynamo.query(
            reading.query(table, listing.limit(), listing.cursor()))))
        .map(response -> {
          List<HumanTask> found = new ArrayList<>();
          for (Map<String, AttributeValue> item : response.items()) {
            found.add(TaskItem.toTask(item));
          }
          return new Results(found,
              reading.cursorAfter(response.lastEvaluatedKey()));
        });
  }

  /**
   * Lê uma página de cada partição do índice por responsável, até
   * {@link #PARTITION_READS} de cada vez, e as junta na ordem do índice.
   */
  @Override
  public Uni<Results> assigned(WorkspaceId workspace,
      AssigneeListing listing) {
    return Uni.createFrom().deferred(() -> {
      TaskInbox inbox = TaskInbox.of(workspace, listing);
      List<Uni<QueryResponse>> reads = new ArrayList<>();
      for (QueryRequest query : inbox.queries(table)) {
        reads.add(Uni.createFrom().completionStage(() -> dynamo.query(query)));
      }
      return Uni.join().all(reads).usingConcurrencyOf(PARTITION_READS)
          .andFailFast().map(inbox::page);
    });
  }

  private Uni<List<TaskId>> idsOf(WorkspaceId workspace, RunId run) {
    QueryRequest request = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :run AND begins_with(sk, :task)")
        .expressionAttributeValues(Map.of(":run",
            TaskTable.text(TaskTable.tasksOfRun(workspace, run)), ":task",
            TaskTable.text(TaskTable.TASK_PREFIX)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> {
      List<TaskId> found = new ArrayList<>();
      return dynamo.queryPaginator(request).items()
          .subscribe(item -> found.add(new TaskId(item.get(TaskItem.TASK).s())))
          .thenApply(done -> found);
    });
  }
}
