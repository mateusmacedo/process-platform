package dev.processplatform.assistance.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionControl;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.PendingSuggestions;
import dev.processplatform.assistance.core.domain.port.out.SuggestionPartsAfter;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.assistance.core.domain.port.out.SuggestionResolutions;
import dev.processplatform.assistance.core.domain.port.out.SuggestionStops;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;

import dev.processplatform.outbox.LogContext;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItemsRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

/**
 * As sugestões no DynamoDB. Cada escrita leva a condição do estado que ela
 * espera encontrar, e quem chega depois perde sem efeito.
 *
 * <p>
 * NOTE: a {@code revision} cresce de um em um a cada parte e, no desfecho,
 * passa ao instante em milissegundos, que é maior que qualquer contagem.
 *
 * <p>
 * NOTE: a tabela apaga o item vencido com atraso (ADR 0032). Por isso o item
 * que passou da retenção já não existe para a leitura nem para a criação.
 */
@ApplicationScoped
public class DynamoSuggestions
    implements
      Suggestions,
      SuggestionProgress,
      SuggestionPartsAfter,
      SuggestionStops,
      SuggestionResolutions,
      PendingSuggestions {

  private static final Logger LOG = Logger.getLogger(DynamoSuggestions.class);
  private static final String ATTEMPT_VALUE = ":attempt";
  private static final String SAME_ATTEMPT = " AND #attempts = "
      + ATTEMPT_VALUE;
  private static final String PENDING_VALUE = ":pending";
  private static final String PREFIX_VALUE = ":prefix";
  private static final String STATUS_NAME = "#status";
  private static final String STOP_NAME = "#stop";

  private final DynamoDbAsyncClient dynamo;
  private final TableName table;
  private final Clock clock;

  public DynamoSuggestions(DynamoDbAsyncClient dynamo, TableName table,
      Clock clock) {
    this.dynamo = dynamo;
    this.table = table;
    this.clock = clock;
  }

  @Override
  public Uni<Suggestion> find(WorkspaceId workspace, SuggestionId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.suggestionKey(workspace, id))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem() && isKept(response.item())
            ? SuggestionItems.toSuggestion(workspace, id, response.item())
            : null);
  }

  @Override
  public Uni<Boolean> create(Suggestion suggestion) {
    return Uni.createFrom().deferred(() -> {
      Map<String, AttributeValue> item = SuggestionItems.of(suggestion);
      item.put(AssistanceTable.CHANGES_PARTITION, AssistanceTable
          .text(AssistanceTable.partitionOf(suggestion.workspace())));
      item.put(AssistanceTable.CHANGES_SORT, changedNow(suggestion.id()));
      ItemSize.require(item, suggestion.workspace(), suggestion.id());
      Put put = Put.builder().tableName(table.value()).item(item)
          .conditionExpression("attribute_not_exists(pk) OR #ttl <= :now")
          .expressionAttributeNames(Map.of("#ttl", AssistanceTable.TTL))
          .expressionAttributeValues(Map.of(":now", now())).build();
      return OpenWorkspaceWrites
          .put(dynamo, table, suggestion.workspace(), put)
          .map(DynamoSuggestions::created);
    });
  }

  private static boolean created(OpenWorkspaceWrites.Outcome outcome) {
    if (outcome == OpenWorkspaceWrites.Outcome.WORKSPACE_CLOSED) {
      throw AssistanceError.workspaceDeleted();
    }
    return outcome == OpenWorkspaceWrites.Outcome.WRITTEN;
  }

  @Override
  public Uni<Boolean> claim(Suggestion attempted) {
    Map<String, AttributeValue> lease = Map.of(SuggestionItems.ATTEMPTS,
        AssistanceTable.number(attempted.attempts()),
        SuggestionItems.LEASED_UNTIL,
        AssistanceTable.instant(attempted.leasedUntil()));
    AttributeValue before = AssistanceTable.number(attempted.attempts() - 1L);
    Map<String, AttributeValue> expected = Map.of(":before", before);
    String previous = " AND #attempts = :before";
    if (attempted.attempts() > 1) {
      return updatePending(attempted, lease, List.of(), previous, expected);
    }
    Map<String, AttributeValue> started = new HashMap<>(lease);
    started.put(SuggestionItems.STAGE,
        AssistanceTable.text(SuggestionStage.READING.value()));
    return written(announced(attempted, started, List.of(), previous,
        expected));
  }

  /** WHY: o texto da pessoa e o desenho saem na mesma escrita do desfecho. */
  @Override
  public Uni<Boolean> conclude(Suggestion concluded) {
    return ended(concluded, "", Map.of());
  }

  @Override
  public Uni<Boolean> concludeAttempt(Suggestion concluded) {
    return ended(concluded, SAME_ATTEMPT, Map.of(ATTEMPT_VALUE,
        AssistanceTable.number(concluded.attempts())));
  }

  private Uni<Boolean> ended(Suggestion concluded, String extraCondition,
      Map<String, AttributeValue> extraValues) {
    return Uni.createFrom().deferred(() -> {
      Map<String, AttributeValue> outcome = SuggestionItems.outcome(concluded);
      outcome.put(SuggestionItems.REVISION,
          AssistanceTable.number(clock.millis()));
      outcome.put(AssistanceTable.CHANGES_SORT, changedNow(concluded.id()));
      ItemSize.require(outcome, concluded.workspace(), concluded.id());
      return updatePending(concluded, outcome, SuggestionItems.MATERIAL,
          extraCondition, extraValues);
    });
  }

  @Override
  public Uni<List<SuggestionPart>> parts(WorkspaceId workspace,
      SuggestionId id) {
    return partsWhere(workspace, "begins_with(#sk, :prefix)", Map.of(
        PREFIX_VALUE, AssistanceTable.text(AssistanceTable.partPrefix(id))));
  }

  @Override
  public Uni<List<SuggestionPart>> partsAfter(WorkspaceId workspace,
      SuggestionId id, int seq) {
    return partsWhere(workspace, "#sk BETWEEN :from AND :to",
        Map.of(":from",
            AssistanceTable.text(AssistanceTable.partSort(id, seq + 1)),
            ":to",
            AssistanceTable.text(AssistanceTable.partPrefix(id) + "~")));
  }

  @Override
  public Uni<Boolean> resolve(WorkspaceId workspace, SuggestionId id,
      RecordedResolution resolution) {
    UpdateItemRequest request = ResolutionWrites
        .first(table, workspace, id, resolution);
    return written(
        Uni.createFrom().completionStage(() -> dynamo.updateItem(request)));
  }

  @Override
  public Uni<RecordedResolution> resolutionOf(WorkspaceId workspace,
      SuggestionId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.suggestionKey(workspace, id))
        .consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? ResolutionWrites.read(response.item())
            : null);
  }

  @Override
  public Uni<Void> discardParts(WorkspaceId workspace, SuggestionId id) {
    return queried(workspace, "begins_with(#sk, :prefix)", Map.of(PREFIX_VALUE,
        AssistanceTable.text(AssistanceTable.partPrefix(id))))
        .onItem().transformToMulti(Multi.createFrom()::iterable)
        .onItem().transformToUniAndConcatenate(this::delete)
        .collect().asList().replaceWithVoid()
        .onFailure().invoke(failure -> LOG.warnf(failure,
            "suggestion_parts_not_discarded %s=%s %s=%s",
            LogContext.WORKSPACE_ID, workspace.value(),
            LogContext.SUGGESTION_ID, id.value()))
        .onFailure().recoverWithNull();
  }

  private Uni<Object> delete(Map<String, AttributeValue> item) {
    DeleteItemRequest request = DeleteItemRequest.builder()
        .tableName(table.value())
        .key(Map.of(AssistanceTable.PARTITION,
            item.get(AssistanceTable.PARTITION), AssistanceTable.SORT,
            item.get(AssistanceTable.SORT)))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.deleteItem(request))
        .map(response -> response);
  }

  @Override
  public Uni<Boolean> append(Suggestion attempted, SuggestionPart part,
      Instant leaseEnd) {
    return Uni.createFrom().deferred(() -> {
      Map<String, AttributeValue> item = PartItems.of(attempted, part);
      ItemSize.require(item, attempted.workspace(), attempted.id());
      TransactWriteItemsRequest request = TransactWriteItemsRequest.builder()
          .transactItems(added(item), advanced(attempted, leaseEnd))
          .build();
      return Transactions
          .retryingConflicts(Uni.createFrom()
              .completionStage(() -> dynamo.transactWriteItems(request)))
          .replaceWith(Boolean.TRUE)
          .onFailure(Transactions::isRefused).recoverWithItem(Boolean.FALSE);
    });
  }

  @Override
  public Uni<Boolean> renew(Suggestion attempted, Instant leaseEnd) {
    return updatePending(attempted,
        Map.of(SuggestionItems.LEASED_UNTIL,
            AssistanceTable.instant(leaseEnd)),
        List.of(), SAME_ATTEMPT,
        Map.of(ATTEMPT_VALUE, AssistanceTable.number(attempted.attempts())));
  }

  @Override
  public Uni<Boolean> enter(Suggestion attempted, SuggestionStage stage,
      String tool) {
    Map<String, AttributeValue> entered = new HashMap<>();
    entered.put(SuggestionItems.STAGE, AssistanceTable.text(stage.value()));
    Map<String, AttributeValue> expected = Map.of(ATTEMPT_VALUE,
        AssistanceTable.number(attempted.attempts()));
    Uni<Object> write;
    if (tool == null) {
      write = Uni.createFrom().deferred(() -> announced(attempted, entered,
          List.of(SuggestionItems.STAGE_TOOL),
          " AND #attempts = :attempt AND (attribute_not_exists(#stage)"
              + " OR #stage <> :stage)",
          expected));
    } else {
      entered.put(SuggestionItems.STAGE_TOOL, AssistanceTable.text(tool));
      write = Uni.createFrom()
          .deferred(() -> consulted(attempted, entered, expected));
    }
    return written(write).onFailure().invoke(failure -> LOG.warnf(failure,
        "suggestion_stage_not_written %s=%s %s=%s stage=%s",
        LogContext.WORKSPACE_ID, attempted.workspace().value(),
        LogContext.SUGGESTION_ID, attempted.id().value(), stage.value()))
        .onFailure().recoverWithItem(Boolean.FALSE);
  }

  // WHY: a leitura que falhou não diz que a pessoa parou; segue-se, e a
  // consulta seguinte decide. O desfecho e cada parte ainda exigem a sugestão
  // pendente.
  @Override
  public Uni<SuggestionControl> control(WorkspaceId workspace,
      SuggestionId id) {
    GetItemRequest request = GetItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.suggestionKey(workspace, id))
        .consistentRead(true).projectionExpression("#status, #stop, #ttl")
        .expressionAttributeNames(Map.of(STATUS_NAME, SuggestionItems.STATUS,
            STOP_NAME, SuggestionItems.STOP_REQUESTED_AT, "#ttl",
            AssistanceTable.TTL))
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem() && isKept(response.item())
            ? controlOf(response.item())
            : SuggestionControl.ENDED)
        .onFailure().invoke(failure -> LOG.warnf(failure,
            "suggestion_control_not_read %s=%s %s=%s",
            LogContext.WORKSPACE_ID, workspace.value(),
            LogContext.SUGGESTION_ID, id.value()))
        .onFailure().recoverWithItem(SuggestionControl.RUNNING);
  }

  @Override
  public Uni<Boolean> requestStop(WorkspaceId workspace, SuggestionId id) {
    UpdateItemRequest request = UpdateItemRequest.builder()
        .tableName(table.value())
        .key(AssistanceTable.suggestionKey(workspace, id))
        .updateExpression("SET #stop = if_not_exists(#stop, :now)")
        .conditionExpression("#status = :pending")
        .expressionAttributeNames(
            Map.of(STOP_NAME, SuggestionItems.STOP_REQUESTED_AT, STATUS_NAME,
                SuggestionItems.STATUS))
        .expressionAttributeValues(Map.of(":now",
            AssistanceTable.instant(clock.instant()), PENDING_VALUE, pending()))
        .build();
    return written(
        Uni.createFrom().completionStage(() -> dynamo.updateItem(request)));
  }

  @Override
  public Uni<List<Suggestion>> pendingIn(WorkspaceId workspace) {
    QueryRequest.Builder request = QueryRequest.builder()
        .tableName(table.value()).consistentRead(true)
        .keyConditionExpression("#pk = :pk AND begins_with(#sk, :prefix)")
        .filterExpression("#type = :type AND #status = :pending")
        .expressionAttributeNames(Map.of("#pk", AssistanceTable.PARTITION,
            "#sk", AssistanceTable.SORT, "#type", AssistanceTable.TYPE,
            STATUS_NAME, SuggestionItems.STATUS))
        .expressionAttributeValues(Map.of(":pk",
            AssistanceTable.text(AssistanceTable.partitionOf(workspace)),
            PREFIX_VALUE,
            AssistanceTable.text(AssistanceTable.SUGGESTION_PREFIX), ":type",
            AssistanceTable.text(SuggestionItems.SUGGESTION_TYPE),
            PENDING_VALUE,
            pending()));
    return pages(request, null, new ArrayList<>())
        .map(items -> items.stream().filter(this::isKept)
            .map(item -> SuggestionItems.toSuggestion(workspace,
                idOf(item), item))
            .toList());
  }

  private Uni<List<SuggestionPart>> partsWhere(WorkspaceId workspace,
      String sortCondition, Map<String, AttributeValue> sortValues) {
    return queried(workspace, sortCondition, sortValues)
        .map(items -> items.stream().filter(this::isKept)
            .map(PartItems::toPart).toList());
  }

  private Uni<List<Map<String, AttributeValue>>> queried(WorkspaceId workspace,
      String sortCondition, Map<String, AttributeValue> sortValues) {
    Map<String, AttributeValue> values = new HashMap<>(sortValues);
    values.put(":pk",
        AssistanceTable.text(AssistanceTable.partitionOf(workspace)));
    QueryRequest.Builder request = QueryRequest.builder()
        .tableName(table.value()).consistentRead(true)
        .keyConditionExpression("#pk = :pk AND " + sortCondition)
        .expressionAttributeNames(Map.of("#pk", AssistanceTable.PARTITION,
            "#sk", AssistanceTable.SORT))
        .expressionAttributeValues(values);
    return pages(request, null, new ArrayList<>());
  }

  private Uni<List<Map<String, AttributeValue>>> pages(
      QueryRequest.Builder request, Map<String, AttributeValue> from,
      List<Map<String, AttributeValue>> read) {
    QueryRequest page = request.exclusiveStartKey(from).build();
    return Uni.createFrom().completionStage(() -> dynamo.query(page))
        .flatMap(response -> {
          read.addAll(response.items());
          return response.hasLastEvaluatedKey()
              && !response.lastEvaluatedKey().isEmpty()
                  ? pages(request, response.lastEvaluatedKey(), read)
                  : Uni.createFrom().item(read);
        });
  }

  private TransactWriteItem added(Map<String, AttributeValue> item) {
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table.value()).item(item)
            .conditionExpression("attribute_not_exists(pk)"))
        .build();
  }

  /**
   * A posse renovada e a mudança anunciada, junto com a parte. Depois do pedido
   * de parar a parte não entra: a proposta é montada com as partes já lidas, e a
   * que chegasse depois apareceria na leitura e ficaria fora dela.
   */
  private TransactWriteItem advanced(Suggestion attempted, Instant leaseEnd) {
    return TransactWriteItem.builder()
        .update(update -> update.tableName(table.value())
            .key(AssistanceTable.suggestionKey(attempted.workspace(),
                attempted.id()))
            .updateExpression(
                "SET #leasedUntil = :leasedUntil, #changed = :changed, "
                    + "#stage = :stage REMOVE #stageTool ADD #revision :one")
            .conditionExpression("#status = :pending AND #attempts = :attempt "
                + "AND attribute_not_exists(#stop)")
            .expressionAttributeNames(Map.of("#leasedUntil",
                SuggestionItems.LEASED_UNTIL, "#changed",
                AssistanceTable.CHANGES_SORT, "#revision",
                SuggestionItems.REVISION, STATUS_NAME, SuggestionItems.STATUS,
                "#attempts", SuggestionItems.ATTEMPTS, "#stage",
                SuggestionItems.STAGE, "#stageTool", SuggestionItems.STAGE_TOOL,
                STOP_NAME, SuggestionItems.STOP_REQUESTED_AT))
            .expressionAttributeValues(Map.of(":leasedUntil",
                AssistanceTable.instant(leaseEnd), ":changed",
                changedNow(attempted.id()), ":one", AssistanceTable.number(1),
                PENDING_VALUE, pending(), ATTEMPT_VALUE,
                AssistanceTable.number(attempted.attempts()), ":stage",
                AssistanceTable.text(SuggestionStage.ASSEMBLING.value()))))
        .build();
  }

  private static SuggestionControl controlOf(
      Map<String, AttributeValue> item) {
    if (!pending().equals(item.get(SuggestionItems.STATUS))) {
      return SuggestionControl.ENDED;
    }
    return item.containsKey(SuggestionItems.STOP_REQUESTED_AT)
        ? SuggestionControl.STOP_REQUESTED
        : SuggestionControl.RUNNING;
  }

  private static SuggestionId idOf(Map<String, AttributeValue> item) {
    return new SuggestionId(item.get(AssistanceTable.SORT).s()
        .substring(AssistanceTable.SUGGESTION_PREFIX.length()));
  }

  private AttributeValue changedNow(SuggestionId id) {
    return AssistanceTable
        .text(AssistanceTable.changeSort(clock.instant(), id.value()));
  }

  /**
   * Muda a sugestão que ainda aguarda.
   *
   * @param set
   *          os atributos novos, cada um citado na expressão pelo próprio nome
   */
  private Uni<Boolean> updatePending(Suggestion suggestion,
      Map<String, AttributeValue> set, List<String> removed,
      String extraCondition, Map<String, AttributeValue> extraValues) {
    UpdateItemRequest request = pendingUpdate(suggestion, set, removed,
        extraCondition, extraValues).build();
    return written(
        Uni.createFrom().completionStage(() -> dynamo.updateItem(request)));
  }

  /**
   * A mesma escrita, que também sobe a revisão e leva a sugestão para a frente
   * no índice de mudanças.
   */
  private Uni<Object> announced(Suggestion suggestion,
      Map<String, AttributeValue> set, List<String> removed,
      String extraCondition, Map<String, AttributeValue> extraValues) {
    return counted(suggestion, set, removed, List.of(SuggestionItems.REVISION),
        extraCondition, extraValues);
  }

  // WHY: a leitura é contada mesmo quando repete a ferramenta, para o teto
  // valer entre tentativas; por isso a escrita não exige mudança de etapa.
  private Uni<Object> consulted(Suggestion suggestion,
      Map<String, AttributeValue> set,
      Map<String, AttributeValue> expected) {
    return counted(suggestion, set, List.of(),
        List.of(SuggestionItems.REVISION, SuggestionItems.READS),
        " AND #attempts = :attempt", expected);
  }

  private Uni<Object> counted(Suggestion suggestion,
      Map<String, AttributeValue> set, List<String> removed,
      List<String> counters, String extraCondition,
      Map<String, AttributeValue> extraValues) {
    Map<String, AttributeValue> changed = new HashMap<>(set);
    changed.put(AssistanceTable.CHANGES_SORT, changedNow(suggestion.id()));
    UpdateItemRequest built = pendingUpdate(suggestion, changed, removed,
        extraCondition, extraValues).build();
    Map<String, String> names = new HashMap<>(built.expressionAttributeNames());
    counters.forEach(counter -> names.put("#" + counter, counter));
    Map<String, AttributeValue> values = new HashMap<>(
        built.expressionAttributeValues());
    values.put(":one", AssistanceTable.number(1));
    UpdateItemRequest request = built.toBuilder()
        .updateExpression(built.updateExpression() + " ADD #"
            + String.join(" :one, #", counters) + " :one")
        .expressionAttributeNames(names).expressionAttributeValues(values)
        .build();
    return Uni.createFrom().completionStage(() -> dynamo.updateItem(request))
        .map(response -> response);
  }

  private UpdateItemRequest.Builder pendingUpdate(Suggestion suggestion,
      Map<String, AttributeValue> set, List<String> removed,
      String extraCondition, Map<String, AttributeValue> extraValues) {
    Map<String, String> names = new HashMap<>();
    names.put(STATUS_NAME, SuggestionItems.STATUS);
    if (!extraCondition.isEmpty()) {
      names.put("#attempts", SuggestionItems.ATTEMPTS);
    }
    Map<String, AttributeValue> values = new HashMap<>(extraValues);
    values.put(PENDING_VALUE, pending());
    List<String> changes = new ArrayList<>();
    set.forEach((attribute, value) -> {
      changes.add("#" + attribute + " = :" + attribute);
      names.put("#" + attribute, attribute);
      values.put(":" + attribute, value);
    });
    removed.forEach(attribute -> names.put("#" + attribute, attribute));
    String removal = removed.isEmpty()
        ? ""
        : " REMOVE #" + String.join(", #", removed);
    return UpdateItemRequest.builder().tableName(table.value())
        .key(AssistanceTable.suggestionKey(suggestion.workspace(),
            suggestion.id()))
        .updateExpression("SET " + String.join(", ", changes) + removal)
        .conditionExpression("#status = :pending" + extraCondition)
        .expressionAttributeNames(names).expressionAttributeValues(values);
  }

  private static Uni<Boolean> written(Uni<?> write) {
    return Transactions.retryingConflicts(write).replaceWith(Boolean.TRUE)
        .onFailure(ConditionalCheckFailedException.class)
        .recoverWithItem(Boolean.FALSE);
  }

  private boolean isKept(Map<String, AttributeValue> item) {
    long expiresAt = Long.parseLong(item.get(AssistanceTable.TTL).n());
    return clock.instant().isBefore(Instant.ofEpochSecond(expiresAt));
  }

  private AttributeValue now() {
    return AssistanceTable.number(clock.instant().getEpochSecond());
  }

  private static AttributeValue pending() {
    return AssistanceTable.text(SuggestionStatus.PENDING.value());
  }
}
