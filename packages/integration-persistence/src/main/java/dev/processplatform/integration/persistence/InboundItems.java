package dev.processplatform.integration.persistence;

import static dev.processplatform.integration.persistence.IntegrationTable.PARTITION;
import static dev.processplatform.integration.persistence.IntegrationTable.SORT;
import static dev.processplatform.integration.persistence.IntegrationTable.TTL;
import static dev.processplatform.integration.persistence.IntegrationTable.instant;
import static dev.processplatform.integration.persistence.IntegrationTable.number;
import static dev.processplatform.integration.persistence.IntegrationTable.text;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import dev.processplatform.integration.core.domain.model.InboundDefinition;
import dev.processplatform.integration.core.domain.model.InboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.InboundTarget;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.PersonId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O mapeamento entre os itens das integrações de entrada e das recepções e os
 * registros do núcleo. Uma integração tem a partição do workspace; cada
 * recepção
 * tem a partição da própria integração.
 */
final class InboundItems {

  static final String TYPE = "type";
  static final String INTEGRATION_TYPE = "inbound-integration";
  static final String RECEPTION_TYPE = "inbound-reception";
  static final String CLIENT_INDEX_PARTITION = "gsi2pk";
  static final String CLIENT_INDEX_SORT = "gsi2sk";
  static final String CLIENT_PREFIX = "CLIENT#";
  static final String CREDENTIAL_ERASED_AT = "credentialErasedAt";

  private InboundItems() {
  }

  static Map<String, AttributeValue> integration(
      InboundIntegration integration) {
    InboundDefinition definition = integration.definition();
    Map<String, AttributeValue> item = new HashMap<>();
    item.put(PARTITION, text(IntegrationTable.workspacePartition(
        integration.workspace())));
    item.put(SORT, text(IntegrationTable.inboundSort(integration.id())));
    item.put(TYPE, text(INTEGRATION_TYPE));
    item.put("id", text(integration.id().value()));
    item.put("workspaceId", text(integration.workspace().value()));
    item.put("name", text(definition.name()));
    item.put("kind", text(definition.kind().name()));
    putOptional(item, "boardId", definition.target().boardId());
    putOptional(item, "columnId", definition.target().columnId());
    item.put("enabled", AttributeValue.builder()
        .bool(definition.enabled()).build());
    item.put("clientId", text(integration.clientId()));
    item.put("revision", number(integration.revision()));
    item.put("removalPending", AttributeValue.builder()
        .bool(integration.removalPending()).build());
    item.put("createdBy", text(integration.createdBy().value()));
    item.put("updatedBy", text(integration.updatedBy().value()));
    item.put("createdAt", text(instant(integration.createdAt())));
    item.put("updatedAt", text(instant(integration.updatedAt())));
    if (integration.credentialErasedAt() != null) {
      item.put(CREDENTIAL_ERASED_AT,
          text(instant(integration.credentialErasedAt())));
    }
    item.put(CLIENT_INDEX_PARTITION,
        text(CLIENT_PREFIX + integration.clientId()));
    item.put(CLIENT_INDEX_SORT, text(clientSort(integration.workspace(),
        integration.id())));
    return item;
  }

  static InboundIntegration toIntegration(Map<String, AttributeValue> item) {
    InboundTarget target = new InboundTarget(
        optionalText(item, "boardId"), optionalText(item, "columnId"));
    InboundDefinition definition = new InboundDefinition(
        item.get("name").s(), InboundKind.valueOf(item.get("kind").s()),
        target, item.get("enabled").bool());
    return new InboundIntegration(
        new IntegrationId(item.get("id").s()),
        new WorkspaceId(item.get("workspaceId").s()), definition,
        item.get("clientId").s(),
        Long.parseLong(item.get("revision").n()),
        item.get("removalPending").bool(),
        new PersonId(item.get("createdBy").s()),
        new PersonId(item.get("updatedBy").s()),
        Instant.parse(item.get("createdAt").s()),
        Instant.parse(item.get("updatedAt").s()), erasedAt(item));
  }

  private static Instant erasedAt(Map<String, AttributeValue> item) {
    AttributeValue at = item.get(CREDENTIAL_ERASED_AT);
    return at == null ? null : Instant.parse(at.s());
  }

  static String clientSort(WorkspaceId workspace, IntegrationId integration) {
    return IntegrationTable.workspacePartition(workspace) + "#"
        + IntegrationTable.inboundSort(integration);
  }

  /**
   * WHY: o TTL de sete dias só apaga a recepção antiga; a tela de atividade lê
   * as recentes, e a chave de ordenação já põe a mais nova primeiro.
   */
  static Map<String, AttributeValue> reception(String partition, String sort,
      InboundReception reception) {
    Map<String, AttributeValue> item = new HashMap<>();
    item.put(PARTITION, text(partition));
    item.put(SORT, text(sort));
    item.put(TYPE, text(RECEPTION_TYPE));
    item.put("receivedAt", text(instant(reception.receivedAt())));
    item.put("senderKey", text(reception.senderKey()));
    item.put("outcome", text(reception.outcome().name()));
    putOptional(item, "reason", reception.reason());
    if (reception.kind() != null) {
      item.put("kind", text(reception.kind().name()));
    }
    putOptional(item, "summary", reception.summary());
    item.put(TTL, number(reception.receivedAt()
        .plus(IntegrationTable.RECEPTION_RETENTION).getEpochSecond()));
    return item;
  }

  static InboundReception toReception(Map<String, AttributeValue> item) {
    return new InboundReception(
        Instant.parse(item.get("receivedAt").s()),
        item.get("senderKey").s(),
        InboundReception.Outcome.valueOf(item.get("outcome").s()),
        optionalText(item, "reason"),
        kindOf(item), optionalText(item, "summary"));
  }

  private static InboundKind kindOf(Map<String, AttributeValue> item) {
    String kind = optionalText(item, "kind");
    return kind == null ? null : InboundKind.valueOf(kind);
  }

  private static void putOptional(Map<String, AttributeValue> item,
      String name, String value) {
    if (value != null) {
      item.put(name, text(value));
    }
  }

  private static String optionalText(Map<String, AttributeValue> item,
      String name) {
    return item.containsKey(name) ? item.get(name).s() : null;
  }
}
