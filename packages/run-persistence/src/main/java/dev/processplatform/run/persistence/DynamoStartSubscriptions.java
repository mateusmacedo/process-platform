package dev.processplatform.run.persistence;

import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.outbox.IdempotencyRecord;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.StartRefusal;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

/**
 * Os vínculos por evento, um item {@code <quadro>#<vínculo>} com os Inícios
 * dele na partição {@code WS#<ws>#STARTS}, e a última ocorrência de cada
 * Início, um item {@code <vínculo>#<nó>} em
 * {@code WS#<ws>#STARTS#BOARD#<quadro>}.
 *
 * <p>
 * NOTE: o vínculo removido ou por coluna fica só com a versão, sem os Inícios,
 * e vence pelo TTL no prazo do recibo das mensagens
 * ({@link CommandRecords#RECEIPT_LIFETIME}), depois do qual a ativação anterior
 * a ele não volta mais da DLQ.
 *
 * <p>
 * WHY: quem procura um nome de sinal ou de mensagem lê a partição do workspace
 * inteira, porque ela tem um item por vínculo por evento, e o quadro só aceita
 * um por processo; o item único troca os Inícios da versão anterior numa
 * gravação só.
 */
@ApplicationScoped
public class DynamoStartSubscriptions implements StartSubscriptions {

  private static final String BOARD = "boardId";
  private static final String BINDING_KEY = "bindingKey";
  private static final String BINDING_VERSION = "bindingVersion";
  private static final String PROCESS = "processId";
  private static final String PROCESS_VERSION = "processVersion";
  private static final String PROCESS_NAME = "processName";
  private static final String ACTIVATED_AT = "activatedAt";
  private static final String STARTS = "starts";
  private static final String NODE = "nodeId";
  private static final String OCCURRED_AT = "occurredAt";
  private static final String RUN = "runId";
  private static final String REFUSAL = "refusal";
  private static final String COUNTED_SINCE = "countedSince";
  private static final String OCCURRENCES = "occurrences";
  private static final String VERSION_VALUE = ":version";
  private static final String NEW_ITEM = "attribute_not_exists(pk) OR ";

  /** NOTE: a mesma versão só volta a valer se a remoção não a apagou. */
  private static final String NEWER_OR_ACTIVE = NEW_ITEM
      + "bindingVersion < :version OR (bindingVersion = :version"
      + " AND attribute_exists(starts))";
  private static final String NOT_OLDER = NEW_ITEM
      + "bindingVersion <= :version";
  private static final String NOT_EARLIER = NEW_ITEM
      + "occurredAt <= :occurredAt";

  private final DynamoDbAsyncClient dynamo;
  private final String table;
  private final PartitionReader partitions;
  private final Clock clock;

  public DynamoStartSubscriptions(DynamoDbAsyncClient dynamo,
      TableName tableName, Clock clock) {
    this.dynamo = dynamo;
    this.table = tableName.value();
    this.partitions = new PartitionReader(dynamo, tableName);
    this.clock = clock;
  }

  @Override
  public Uni<Stored> of(WorkspaceId workspace, BoardId board,
      String bindingKey) {
    GetItemRequest request = GetItemRequest.builder().tableName(table)
        .key(keyOf(workspace, board, bindingKey)).consistentRead(true).build();
    return Uni.createFrom().completionStage(() -> dynamo.getItem(request))
        .map(response -> response.hasItem()
            ? new Stored(intOf(response.item(), BINDING_VERSION),
                bindingOf(workspace, response.item()))
            : Stored.nothing());
  }

  @Override
  public Uni<List<StartBinding>> activeIn(WorkspaceId workspace) {
    return partitions.itemsIn(RunTable.startBindings(workspace))
        .map(items -> items.stream()
            .flatMap(item -> bindingOf(workspace, item).stream()).toList());
  }

  @Override
  public Uni<Boolean> activate(StartBinding binding) {
    Map<String, AttributeValue> item = versionOf(binding.workspace(),
        binding.board(), binding.binding());
    item.put(PROCESS, RunTable.text(binding.process().processId()));
    item.put(PROCESS_VERSION, RunTable.number(binding.process().version()));
    item.put(PROCESS_NAME, RunTable.text(binding.processName()));
    item.put(ACTIVATED_AT, RunTable.text(binding.activatedAt().toString()));
    item.put(STARTS,
        RunTable.text(StartSubscriptionEntry.write(binding.starts())));
    return putIf(NEWER_OR_ACTIVE, VERSION_VALUE, item.get(BINDING_VERSION),
        item);
  }

  @Override
  public Uni<Boolean> retire(WorkspaceId workspace, BoardId board,
      BindingRef binding) {
    Map<String, AttributeValue> item = versionOf(workspace, board, binding);
    item.put(IdempotencyRecord.EXPIRES_AT, RunTable.number(clock.instant()
        .plus(CommandRecords.RECEIPT_LIFETIME).getEpochSecond()));
    return putIf(NOT_OLDER, VERSION_VALUE, item.get(BINDING_VERSION), item);
  }

  @Override
  public Uni<Void> occurred(WorkspaceId workspace, LastStart last) {
    Map<String, AttributeValue> item = new HashMap<>(RunTable.keyOf(
        RunTable.lastStarts(workspace, last.board()),
        last.bindingKey() + RunTable.SEPARATOR + last.node()));
    item.put(BINDING_KEY, RunTable.text(last.bindingKey()));
    item.put(NODE, RunTable.text(last.node()));
    item.put(OCCURRED_AT, RunTable.text(RunTable.sortable(last.at())));
    last.run().ifPresent(run -> item.put(RUN, RunTable.text(run.value())));
    last.refusal().ifPresent(
        refusal -> item.put(REFUSAL, RunTable.text(refusal.value())));
    last.count().ifPresent(count -> {
      item.put(COUNTED_SINCE, RunTable.text(count.since().toString()));
      item.put(OCCURRENCES, RunTable.number(count.occurrences()));
    });
    return putIf(NOT_EARLIER, ":occurredAt", item.get(OCCURRED_AT), item)
        .replaceWithVoid();
  }

  @Override
  public Uni<List<LastStart>> lastIn(WorkspaceId workspace, BoardId board) {
    return partitions.itemsIn(RunTable.lastStarts(workspace, board))
        .map(items -> items.stream().map(item -> lastOf(board, item))
            .toList());
  }

  private Uni<Boolean> putIf(String condition, String name,
      AttributeValue value, Map<String, AttributeValue> item) {
    PutItemRequest request = PutItemRequest.builder().tableName(table)
        .item(item).conditionExpression(condition)
        .expressionAttributeValues(Map.of(name, value)).build();
    return Uni.createFrom().completionStage(() -> dynamo.putItem(request))
        .replaceWith(true).onFailure(ConditionalCheckFailedException.class)
        .recoverWithItem(false);
  }

  private static Map<String, AttributeValue> versionOf(WorkspaceId workspace,
      BoardId board, BindingRef binding) {
    Map<String, AttributeValue> item = new HashMap<>(
        keyOf(workspace, board, binding.key()));
    item.put(BOARD, RunTable.text(board.value()));
    item.put(BINDING_KEY, RunTable.text(binding.key()));
    item.put(BINDING_VERSION, RunTable.number(binding.version()));
    return item;
  }

  private static Optional<StartBinding> bindingOf(WorkspaceId workspace,
      Map<String, AttributeValue> item) {
    return Optional.ofNullable(item.get(STARTS))
        .map(starts -> new StartBinding(workspace,
            new BoardId(item.get(BOARD).s()),
            new BindingRef(item.get(BINDING_KEY).s(),
                intOf(item, BINDING_VERSION)),
            new ProcessRef(item.get(PROCESS).s(),
                intOf(item, PROCESS_VERSION)),
            item.get(PROCESS_NAME).s(),
            Instant.parse(item.get(ACTIVATED_AT).s()),
            StartSubscriptionEntry.read(starts.s())));
  }

  private static LastStart lastOf(BoardId board,
      Map<String, AttributeValue> item) {
    return new LastStart(board, item.get(BINDING_KEY).s(), item.get(NODE).s(),
        Instant.parse(item.get(OCCURRED_AT).s()),
        textOf(item, RUN).map(RunId::new),
        textOf(item, REFUSAL)
            .map(refusal -> RunTable.stored(StartRefusal.values(),
                StartRefusal::value, refusal)),
        textOf(item, COUNTED_SINCE).map(Instant::parse)
            .map(since -> new LastStart.Count(since,
                intOf(item, OCCURRENCES))));
  }

  private static Optional<String> textOf(Map<String, AttributeValue> item,
      String attribute) {
    return Optional.ofNullable(item.get(attribute)).map(AttributeValue::s);
  }

  private static int intOf(Map<String, AttributeValue> item,
      String attribute) {
    return Integer.parseInt(item.get(attribute).n());
  }

  private static Map<String, AttributeValue> keyOf(WorkspaceId workspace,
      BoardId board, String bindingKey) {
    return RunTable.keyOf(RunTable.startBindings(workspace),
        board.value() + RunTable.SEPARATOR + bindingKey);
  }
}
