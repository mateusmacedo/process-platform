package dev.processplatform.board.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.outbox.TransactionActions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.GetItemEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.IgnoreNullsMode;
import software.amazon.awssdk.enhanced.dynamodb.model.Page;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryEnhancedRequest;
import software.amazon.awssdk.enhanced.dynamodb.model.UpdateItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * As automações do quadro, na partição dele. A escrita tem a condição da
 * revisão lida, e a gravação, o recibo e os fatos saem na mesma transação
 * (como os tipos de cartão).
 */
@ApplicationScoped
public class DynamoAutomations implements Automations {

  private static final int AUTOMATION_ACTION = 0;
  private static final String CHANGED = "A automação mudou desde a última"
      + " leitura. Recarregue e tente de novo.";
  private static final TableSchema<AutomationItem> AUTOMATION_SCHEMA = TableSchema
      .fromBean(AutomationItem.class);

  private final String table;
  private final DynamoDbAsyncTable<AutomationItem> automations;
  private final CommandRecords records;

  public DynamoAutomations(DynamoDbEnhancedAsyncClient client,
      TableName tableName, CommandRecords records) {
    this.table = tableName.value();
    this.automations = client.table(tableName.value(), AUTOMATION_SCHEMA);
    this.records = records;
  }

  @Override
  public Uni<List<Automation>> of(WorkspaceId workspace, BoardId board) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortBeginsWith(Key.builder()
            .partitionValue(BoardTable.board(workspace, board))
            .sortValue(BoardTable.AUTOMATION_PREFIX).build()))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> {
      List<Automation> found = new ArrayList<>();
      return automations.query(request).items()
          .subscribe(item -> found.add(item.toAutomation(workspace)))
          .thenApply(done -> found);
    });
  }

  @Override
  public Uni<Automation> find(WorkspaceId workspace, BoardId board,
      AutomationId id) {
    GetItemEnhancedRequest request = GetItemEnhancedRequest.builder()
        .key(BoardTable.key(BoardTable.board(workspace, board),
            BoardTable.automation(id)))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> automations.getItem(request))
        .onItem().ifNotNull().transform(item -> item.toAutomation(workspace));
  }

  @Override
  public Uni<Automation> create(WorkspaceId workspace,
      Change<Automation> creation, CommandContext context) {
    Automation automation = creation.state();
    Revision stored = automation.revision().next();
    Map<String, AttributeValue> image = imageOf(workspace, automation, stored);
    return commit(records::commitWhileOpen, workspace,
        BoardTable.put(table, image, BoardTable.ABSENT), creation, context,
        Outcome.CREATED, image);
  }

  @Override
  public Uni<Automation> save(WorkspaceId workspace,
      Change<Automation> change, CommandContext context) {
    return saved(records::commitWhileOpen, workspace, change, context);
  }

  @Override
  public Uni<Automation> saveForShutdown(WorkspaceId workspace,
      Change<Automation> change, CommandContext context) {
    return saved(records::commit, workspace, change, context);
  }

  private Uni<Automation> saved(Commit commit, WorkspaceId workspace,
      Change<Automation> change, CommandContext context) {
    Automation automation = change.state();
    Revision stored = automation.revision().next();
    Map<String, AttributeValue> image = imageOf(workspace, automation, stored);
    return commit(commit, workspace, BoardTable.put(table, image,
        BoardTable.revisionIs(automation.revision().value())), change, context,
        Outcome.CHANGED, image);
  }

  @Override
  public Uni<Void> delete(WorkspaceId workspace, Change<Automation> removal,
      CommandContext context) {
    Automation automation = removal.state();
    TransactWriteItem deletion = BoardTable.delete(table,
        BoardTable.keyOf(BoardTable.board(workspace, automation.board()),
            BoardTable.automation(automation.id())),
        BoardTable.revisionIs(automation.revision().value()));
    return records
        .commit(List.of(deletion),
            new CommandRecords.Written(workspace, context, removal.facts(),
                automation.revision().next(), Outcome.DELETED, null)
                .on(automation.board()),
            DynamoAutomations::refusal)
        .replaceWithVoid();
  }

  @Override
  public Uni<List<ScheduledAutomation>> dueSchedules(Instant now, int limit) {
    QueryEnhancedRequest request = QueryEnhancedRequest.builder()
        .queryConditional(QueryConditional.sortLessThanOrEqualTo(Key.builder()
            .partitionValue(BoardTable.SCHEDULE_PARTITION)
            .sortValue(BoardTable.fireAt(now)).build()))
        .limit(limit).build();
    return Uni.createFrom().completionStage(() -> {
      List<Page<AutomationItem>> pages = new ArrayList<>(1);
      return automations.index(BoardTable.SCHEDULE_INDEX).query(request)
          .limit(1).subscribe(pages::add)
          .thenApply(done -> dueOf(pages));
    });
  }

  @Override
  public Uni<Boolean> advanceSchedule(ScheduledAutomation due,
      Instant nextFireAt) {
    AutomationItem advance = new AutomationItem();
    advance.setPk(BoardTable.board(due.workspace(), due.board()));
    advance.setSk(BoardTable.automation(due.id()));
    advance.setGsi6sk(BoardTable.fireAt(nextFireAt));
    UpdateItemEnhancedRequest<AutomationItem> request = UpdateItemEnhancedRequest
        .builder(AutomationItem.class).item(advance)
        .ignoreNullsMode(IgnoreNullsMode.MAPS_ONLY)
        .conditionExpression(Expression.builder()
            .expression("#gsi6sk = :expected")
            .putExpressionName("#gsi6sk", "gsi6sk")
            .putExpressionValue(":expected",
                AttributeValue.fromS(BoardTable.fireAt(due.nextFireAt())))
            .build())
        .build();
    return Uni.createFrom()
        .completionStage(() -> automations.updateItem(request))
        .map(updated -> true)
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithItem(false);
  }

  private static List<ScheduledAutomation> dueOf(
      List<Page<AutomationItem>> pages) {
    return pages.get(0).items().stream().map(AutomationItem::toScheduled)
        .toList();
  }

  /** {@code CommandRecords.commit} ou {@code commitWhileOpen}. */
  @FunctionalInterface
  private interface Commit {
    Uni<Receipt> apply(List<TransactWriteItem> aggregate,
        CommandRecords.Written written,
        Function<TransactionCanceledException, Throwable> refusal);
  }

  private Uni<Automation> commit(Commit commit, WorkspaceId workspace,
      TransactWriteItem write, Change<Automation> change,
      CommandContext context, Outcome outcome,
      Map<String, AttributeValue> image) {
    Automation automation = change.state();
    Revision stored = automation.revision().next();
    return commit
        .apply(List.of(write),
            new CommandRecords.Written(workspace, context, change.facts(),
                stored, outcome, image).on(automation.board()),
            DynamoAutomations::refusal)
        .map(winner -> winner == null
            ? revised(automation, stored)
            : winner.result(Automation.class));
  }

  private static Map<String, AttributeValue> imageOf(WorkspaceId workspace,
      Automation automation, Revision stored) {
    return AUTOMATION_SCHEMA.itemToMap(
        AutomationItem.of(workspace, automation, stored), true);
  }

  private static Throwable refusal(TransactionCanceledException canceled) {
    if (TransactionActions.refusedAt(canceled, AUTOMATION_ACTION)) {
      return BoardError.preconditionFailed(CHANGED);
    }
    return canceled;
  }

  private static Automation revised(Automation automation, Revision stored) {
    return new Automation(automation.id(), automation.board(),
        automation.workspace(), automation.scope(), automation.definition(),
        automation.createdAt(), automation.createdBy(),
        automation.updatedAt(), automation.updatedBy(), stored);
  }
}
