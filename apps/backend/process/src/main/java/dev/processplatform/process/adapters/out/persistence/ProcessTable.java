package dev.processplatform.process.adapters.out.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerType;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.core.async.SdkPublisher;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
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
 * as arquivadas, o que dá página exata sem filtro. A conexão e o índice de uso
 * dela dividem a partição {@code WS#<ws>#CONNECTION#<id>}, e o {@code gsi1}
 * também lista as conexões do workspace por nome (ADR 0044). O parceiro fica
 * na partição {@code WS#<ws>#PARTNER#<id>}, a reserva do nome dele é por tipo,
 * e o {@code gsi1} lista os parceiros do workspace por tipo e nome. O índice de
 * uso do parceiro divide a partição com ele, como o da conexão (ADR 0059).
 */
final class ProcessTable {

  static final String BY_NAME_INDEX = "gsi1";
  static final String DEFINITION_SORT_KEY = "PROCESS";
  static final String NAME_SORT_KEY = "NAME";
  static final String RECEIPT_SORT_KEY = "RECEIPT";
  static final String REVISION_PREFIX = "REVISION#";
  static final String SAMPLE_SET_PREFIX = "SAMPLESET#";
  static final String SAMPLE_SETS_SORT_KEY = "SAMPLESETS";
  private static final String SAMPLE_SET_NAME_PREFIX = "SAMPLENAME#";
  static final String VERSION_PREFIX = "VERSION#";
  static final String CONNECTION_SORT_KEY = "CONNECTION";
  static final String PARTNER_SORT_KEY = "PARTNER";
  private static final String USAGE_PREFIX = "USAGE#";
  private static final String NAME_PREFIX = "NAME#";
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
    return NAME_PREFIX + nameKey + "#" + id.value();
  }

  /** WHY: com largura fixa, a ordem do texto é a do número. */
  static String revision(long number) {
    return REVISION_PREFIX + String.format(NUMBER_FORMAT, number);
  }

  static String sampleSet(SampleSetId id) {
    return SAMPLE_SET_PREFIX + id.value();
  }

  static String sampleSetName(String nameKey) {
    return SAMPLE_SET_NAME_PREFIX + nameKey;
  }

  static String version(int number) {
    return VERSION_PREFIX + String.format(NUMBER_FORMAT, number);
  }

  static String published(DraftRevisionId revision) {
    return PUBLISHED_PREFIX + revision.value();
  }

  static String connection(WorkspaceId workspace, ConnectionId id) {
    return "WS#" + workspace.value() + "#CONNECTION#" + id.value();
  }

  static String connectionName(WorkspaceId workspace, String nameKey) {
    return "WS#" + workspace.value() + "#CONNECTIONNAME#" + nameKey;
  }

  static String connectionListing(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#CONNECTIONS";
  }

  static String connectionByName(String nameKey, ConnectionId id) {
    return NAME_PREFIX + nameKey + "#" + id.value();
  }

  /** O uso da conexão pela versão {@code number} do processo. */
  static String usage(ProcessId process, int number) {
    return USAGE_PREFIX + process.value() + "#"
        + String.format(NUMBER_FORMAT, number);
  }

  /** O começo da ordenação dos itens de uso, que a consulta filtra. */
  static String usages() {
    return USAGE_PREFIX;
  }

  static Map<String, AttributeValue> connectionKey(WorkspaceId workspace,
      ConnectionId id) {
    return keyOf(connection(workspace, id), CONNECTION_SORT_KEY);
  }

  static String partner(WorkspaceId workspace, PartnerId id) {
    return "WS#" + workspace.value() + "#PARTNER#" + id.value();
  }

  static String partnerName(WorkspaceId workspace, PartnerType type,
      String nameKey) {
    return "WS#" + workspace.value() + "#PARTNERNAME#" + type.value() + "#"
        + nameKey;
  }

  static String partnerListing(WorkspaceId workspace) {
    return "WS#" + workspace.value() + "#PARTNERS";
  }

  /** O começo da ordenação dos parceiros de um tipo, que a lista filtra. */
  static String partnersOf(PartnerType type) {
    return "TYPE#" + type.value() + "#";
  }

  static String partnerByName(PartnerType type, String nameKey,
      PartnerId id) {
    return partnersOf(type) + NAME_PREFIX + nameKey + "#" + id.value();
  }

  static Map<String, AttributeValue> partnerKey(WorkspaceId workspace,
      PartnerId id) {
    return keyOf(partner(workspace, id), PARTNER_SORT_KEY);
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
    return TransactWriteItem.builder()
        .put(put -> put.tableName(table).item(item)
            .conditionExpression("attribute_not_exists(pk)"))
        .build();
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

  /** Se a ação {@code index} foi disputada por outra transação em curso. */
  static boolean disputedAt(TransactionCanceledException canceled, int index) {
    List<CancellationReason> reasons = canceled.cancellationReasons();
    return index < reasons.size()
        && TRANSACTION_CONFLICT.equals(reasons.get(index).code());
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
