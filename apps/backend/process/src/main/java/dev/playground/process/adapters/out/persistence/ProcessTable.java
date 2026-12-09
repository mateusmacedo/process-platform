package dev.playground.process.adapters.out.persistence;

import dev.playground.process.core.domain.model.DraftRevisionId;
import dev.playground.process.core.domain.model.PersonId;
import dev.playground.process.core.domain.model.ProcessId;
import dev.playground.process.core.domain.model.IdempotencyKey;
import dev.playground.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import software.amazon.awssdk.core.async.SdkPublisher;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * NOTE: uma tabela só, com toda chave começando pelo workspace (ADR 0033), no
 * desenho do README do serviço. A definição, as revisões do rascunho, as
 * versões e as marcas das revisões publicadas dividem a partição
 * {@code WS#<ws>#PROCESS#<id>}; o nome reservado e o recibo da chave de
 * idempotência ficam em partições próprias. O índice {@code gsi1} lista as
 * definições do workspace por nome, uma partição para as ativas e outra para
 * as arquivadas, o que dá página exata sem filtro.
 */
final class ProcessTable {

  static final String BY_NAME_INDEX = "gsi1";
  static final String DEFINITION_SORT_KEY = "PROCESS";
  static final String NAME_SORT_KEY = "NAME";
  static final String RECEIPT_SORT_KEY = "RECEIPT";
  static final String REVISION_PREFIX = "REVISION#";
  static final String VERSION_PREFIX = "VERSION#";
  private static final String PUBLISHED_PREFIX = "PUBLISHED#";
  private static final String CONDITION_FAILED = "ConditionalCheckFailed";
  private static final String TRANSACTION_CONFLICT = "TransactionConflict";
  private static final String NUMBER_FORMAT = "%010d";

  private ProcessTable() {
  }

  static String partition(WorkspaceId workspace, ProcessId id) {
    return "WS#" + workspace.value() + "#PROCESS#" + id.value();
  }

  static String nameReservation(WorkspaceId workspace, String nameKey) {
    return "WS#" + workspace.value() + "#PROCESSNAME#" + nameKey;
  }

  static String listing(WorkspaceId workspace, boolean archived) {
    return "WS#" + workspace.value() + "#PROCESSES#"
        + (archived ? "ARCHIVED" : "ACTIVE");
  }

  /**
   * WHY: a ordenação do índice é a da chave; com o nome sem caixa, a lista sai
   * por nome, e o id no fim desempata.
   */
  static String byName(String nameKey, ProcessId id) {
    return "NAME#" + nameKey + "#" + id.value();
  }

  /** WHY: com largura fixa, a ordem do texto é a do número. */
  static String revision(long number) {
    return REVISION_PREFIX + String.format(NUMBER_FORMAT, number);
  }

  static String version(int number) {
    return VERSION_PREFIX + String.format(NUMBER_FORMAT, number);
  }

  static String published(DraftRevisionId revision) {
    return PUBLISHED_PREFIX + revision.value();
  }

  static String receipt(WorkspaceId workspace, PersonId actor,
      IdempotencyKey key) {
    return "WS#" + workspace.value() + "#IDEMPOTENCY#" + actor.value() + "#"
        + key.value();
  }

  static Map<String, AttributeValue> keyOf(String partition, String sort) {
    return Map.of("pk", Attributes.text(partition), "sk",
        Attributes.text(sort));
  }

  static Map<String, AttributeValue> definitionKey(WorkspaceId workspace,
      ProcessId id) {
    return keyOf(partition(workspace, id), DEFINITION_SORT_KEY);
  }

  /** A gravação de um item que ainda não existe. */
  static TransactWriteItem putAbsent(String table,
      Map<String, AttributeValue> item) {
    Put put = Put.builder().tableName(table).item(item)
        .conditionExpression("attribute_not_exists(pk)").build();
    return TransactWriteItem.builder().put(put).build();
  }

  /** Todas as linhas de todas as páginas da consulta, já no domínio. */
  static <T> Uni<List<T>> collect(SdkPublisher<QueryResponse> pages,
      Function<Map<String, AttributeValue>, T> toDomain) {
    return Uni.createFrom().completionStage(() -> {
      List<T> found = new ArrayList<>();
      return pages
          .subscribe(page -> page.items()
              .forEach(item -> found.add(toDomain.apply(item))))
          .thenApply(done -> found);
    });
  }

  /** Se a condição da ação {@code index} da transação foi a que falhou. */
  static boolean refusedAt(TransactionCanceledException canceled, int index) {
    List<CancellationReason> reasons = canceled.cancellationReasons();
    return index < reasons.size()
        && CONDITION_FAILED.equals(reasons.get(index).code());
  }

  /**
   * Se outra transação em curso disputou algum item desta: o DynamoDB cancela
   * com {@code TransactionConflict} quando a outra ainda não terminou, sem ter
   * conferido a condição.
   */
  static boolean disputed(TransactionCanceledException canceled) {
    return canceled.cancellationReasons().stream()
        .anyMatch(reason -> TRANSACTION_CONFLICT.equals(reason.code()));
  }
}
