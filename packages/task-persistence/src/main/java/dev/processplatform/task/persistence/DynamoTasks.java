package dev.processplatform.task.persistence;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.outbox.TransactionActions;
import dev.processplatform.outbox.WriteDisputeLines;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.Change;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskFact;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteDispute;
import dev.processplatform.task.core.domain.port.out.Tasks;
import dev.processplatform.task.core.domain.port.out.WriteDisputes;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: as tarefas na tabela do serviço. Toda gravação passa pelo
 * {@link CommandRecords}, que junta à transação o recibo e a outbox, e regrava
 * o lugar da tarefa na caixa de cada candidato ({@link CandidateItem}), porque
 * o estado dela é o começo da ordem da caixa; o {@code ofRun} lê o índice da
 * execução com leitura forte e depois cada tarefa, uma de cada vez. O registro
 * do controle da execução fica na partição dela.
 */
@ApplicationScoped
public class DynamoTasks implements Tasks {

  private static final String STEP_KIND = "stepKind";
  private static final String EXISTS = "A tarefa já existe.";
  private static final String CHANGED = "A tarefa mudou desde a leitura."
      + " Recarregue e tente de novo.";
  private static final String RUN_CHANGED = "O controle da execução mudou"
      + " desde a leitura. Recarregue e tente de novo.";

  /**
   * WHY: a caixa de quem tem muitos papéis e agrupamentos lê uma partição por
   * papel e por agrupamento, e depois a tarefa de cada lugar de candidato; o
   * limite evita abrir todas as leituras de uma vez.
   */
  static final int PARTITION_READS = 4;

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final CommandRecords records;
  private final MetricLines metrics;
  private final WriteDisputes disputes;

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
    this.disputes = new LoggedWriteDisputes(
        new WriteDisputeLines(metrics));
  }

  @Override
  public void disputeEnded(WriteDispute dispute) {
    disputes.disputeEnded(dispute);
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
   * da execução, os lugares dela na caixa dos candidatos, os dados do processo
   * que ela mostra, quando há, e a guarda do controle da execução lido. Depois
   * de gravada, mede se ela abriu sem candidato.
   */
  @Override
  public Uni<HumanTask> create(WorkspaceId workspace,
      Change<HumanTask> creation, ProcessData data, RunStatus runSeen,
      CommandContext context) {
    HumanTask task = creation.state();
    Revision stored = task.revision().next();
    Map<String, AttributeValue> image = TaskItem.of(workspace, task, stored);
    List<TransactWriteItem> writes = new ArrayList<>();
    writes.add(TransactionActions.putIfAbsent(table, image));
    writes.add(TaskTable.put(table, TaskItem.inRun(workspace, task)));
    writes.addAll(places(workspace, task));
    if (!data.isEmpty()) {
      writes.add(TaskTable.put(table,
          ProcessDataItem.of(workspace, task.id(), data)));
    }
    return records.commit(writes,
        new CommandRecords.Written(workspace, task.id(), context,
            creation.facts(), stored, Outcome.CREATED, image),
        List.of(unchanged(workspace, runSeen)),
        () -> TaskError.conflict(EXISTS))
        .invoke(() -> measureUnassigned(task));
  }

  /**
   * A tarefa criada, como a medida {@code UnassignedTasks} (EMF): 1 na que
   * ninguém pode assumir e 0 nas outras, para a soma contar as primeiras e a
   * média dar a proporção delas.
   */
  private void measureUnassigned(HumanTask task) {
    metrics.count(MetricLines.UNASSIGNED_TASKS,
        task.candidates().isEmpty() ? 1 : 0,
        Map.of(STEP_KIND, task.form().kind().name()));
  }

  @Override
  public Uni<ProcessData> processData(WorkspaceId workspace, TaskId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(ProcessDataItem.keyOf(workspace, id)).consistentRead(true)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? ProcessDataItem.toData(response.item())
            : ProcessData.NONE);
  }

  /**
   * WHY: a guarda regrava o registro lido, sem mudança, com a condição da
   * revisão lida, e não usa uma {@code ConditionCheck}: a role da função não
   * tem {@code ConditionCheckItem}.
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

  /**
   * Grava a tarefa inteira e os lugares dela na caixa dos candidatos, sobre a
   * revisão lida.
   */
  @Override
  public Uni<HumanTask> save(WorkspaceId workspace, Change<HumanTask> change,
      CommandContext context) {
    return placesLeft(workspace, change)
        .flatMap(left -> save(workspace, change, left, context))
        .invoke(() -> measureWait(change));
  }

  private Uni<HumanTask> save(WorkspaceId workspace, Change<HumanTask> change,
      List<TransactWriteItem> placesLeft, CommandContext context) {
    HumanTask task = change.state();
    Revision stored = task.revision().next();
    Map<String, AttributeValue> image = TaskItem.of(workspace, task, stored);
    List<TransactWriteItem> writes = new ArrayList<>();
    writes.add(TransactionActions.putOverRevision(table, image,
        task.revision().value()));
    writes.addAll(places(workspace, task));
    writes.addAll(placesLeft);
    return records.commit(writes,
        new CommandRecords.Written(workspace, task.id(), context,
            change.facts(), stored, Outcome.CHANGED, image),
        () -> TaskError.conflict(CHANGED));
  }

  private List<TransactWriteItem> places(WorkspaceId workspace,
      HumanTask task) {
    List<TransactWriteItem> places = new ArrayList<>();
    for (Map<String, AttributeValue> place : CandidateItem.of(workspace,
        task)) {
      places.add(TaskTable.put(table, place));
    }
    return places;
  }

  /**
   * As remoções dos lugares da caixa que a mudança de candidatos deixa para
   * trás.
   *
   * <p>
   * WHY: os lugares gravados não estão no estado da mudança, que é o novo, e
   * são lidos só quando os candidatos mudam. Eles só mudam na transação que
   * muda a revisão da tarefa; se outra gravação passar entre a leitura da
   * tarefa e esta, a condição da revisão recusa esta.
   */
  private Uni<List<TransactWriteItem>> placesLeft(WorkspaceId workspace,
      Change<HumanTask> change) {
    if (!changesCandidates(change)) {
      return Uni.createFrom().item(List.of());
    }
    HumanTask task = change.state();
    QueryRequest request = CandidateItem.query(table, workspace, task.id());
    return Uni.createFrom().completionStage(() -> dynamo.query(request))
        .map(response -> CandidateItem.removals(table, response.items(),
            workspace, task));
  }

  private static boolean changesCandidates(Change<HumanTask> change) {
    for (TaskFact fact : change.facts()) {
      if (fact instanceof TaskFact.TaskAssigned
          || fact instanceof TaskFact.TaskInherited) {
        return true;
      }
    }
    return false;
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
        Map.of(STEP_KIND, task.form().kind().name())));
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
   * {@link #PARTITION_READS} de cada vez, junta-as na ordem do índice e lê a
   * tarefa de cada lugar de candidato.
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
          .andFailFast().map(inbox::page)
          .flatMap(page -> tasksOf(workspace, page));
    });
  }

  private Uni<Results> tasksOf(WorkspaceId workspace, TaskInbox.Page page) {
    List<Uni<Optional<HumanTask>>> reads = new ArrayList<>();
    for (Map<String, AttributeValue> item : page.items()) {
      reads.add(taskOf(workspace, item));
    }
    return Uni.join().all(reads).usingConcurrencyOf(PARTITION_READS)
        .andFailFast()
        .map(found -> new Results(presentOf(found), page.nextCursor()));
  }

  /** Vazio quando a tarefa já não está nesse lugar da caixa. */
  private Uni<Optional<HumanTask>> taskOf(WorkspaceId workspace,
      Map<String, AttributeValue> item) {
    if (!CandidateItem.isPlace(item)) {
      return Uni.createFrom().item(Optional.of(TaskItem.toTask(item)));
    }
    return find(workspace, new TaskId(item.get(TaskItem.TASK).s()))
        .map(task -> Optional.ofNullable(task)
            .filter(found -> CandidateItem.holds(item, found)));
  }

  private static List<HumanTask> presentOf(List<Optional<HumanTask>> found) {
    List<HumanTask> tasks = new ArrayList<>();
    for (Optional<HumanTask> task : found) {
      task.ifPresent(tasks::add);
    }
    return tasks;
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
