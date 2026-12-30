package dev.processplatform.assistance.persistence;

import static dev.processplatform.assistance.persistence.AssistanceTable.flag;
import static dev.processplatform.assistance.persistence.AssistanceTable.instant;
import static dev.processplatform.assistance.persistence.AssistanceTable.number;
import static dev.processplatform.assistance.persistence.AssistanceTable.text;
import static dev.processplatform.assistance.persistence.AssistanceTable.toInstant;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.Receipts;
import dev.processplatform.inference.domain.model.InferenceProvider;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/** O item da configuração do espaço e o registro do núcleo. */
final class SettingsItems {

  static final String REVISION = "revision";

  private static final String ENABLED = "enabled";
  private static final String PROVIDER = "provider";
  private static final String ENABLED_SINCE = "enabledSince";
  private static final String CHANGED_BY = "changedBy";
  private static final String CHANGED_AT = "changedAt";
  private static final String REQUEST_HASH = "requestHash";

  private SettingsItems() {
  }

  static Map<String, AttributeValue> of(AssistanceSettings settings) {
    Map<String, AttributeValue> item = new HashMap<>(
        AssistanceTable.settingsKey(settings.workspace()));
    item.put(AssistanceTable.TYPE, text("assistance-settings"));
    item.put(ENABLED, flag(settings.enabled()));
    item.put(REVISION, number(settings.revision()));
    item.put(CHANGED_BY, text(settings.changedBy().value()));
    item.put(CHANGED_AT, instant(settings.changedAt()));
    if (settings.provider() != null) {
      item.put(PROVIDER, text(settings.provider().value()));
    }
    if (settings.enabledSince() != null) {
      item.put(ENABLED_SINCE, instant(settings.enabledSince()));
    }
    return item;
  }

  /**
   * O recibo da gravação, com a configuração que ela deixou. A tabela o apaga
   * depois de {@link Receipts#DEFAULT_LIFETIME}.
   */
  static Map<String, AttributeValue> receipt(AssistanceSettings settings,
      NewReceipt receipt) {
    Map<String, AttributeValue> item = new HashMap<>(of(settings));
    item.putAll(AssistanceTable.receiptKey(settings.workspace(),
        receipt.scope()));
    item.put(AssistanceTable.TYPE, text("assistance-settings-receipt"));
    item.put(REQUEST_HASH, text(receipt.requestHash()));
    item.put(AssistanceTable.TTL, number(settings.changedAt()
        .plus(Receipts.DEFAULT_LIFETIME).getEpochSecond()));
    return item;
  }

  static Receipt toReceipt(WorkspaceId workspace,
      Map<String, AttributeValue> item) {
    return new Receipt(item.get(REQUEST_HASH).s(), toSettings(workspace, item));
  }

  static AssistanceSettings toSettings(WorkspaceId workspace,
      Map<String, AttributeValue> item) {
    InferenceProvider provider = item.containsKey(PROVIDER)
        ? InferenceProvider.of(item.get(PROVIDER).s()).orElseThrow()
        : null;
    return new AssistanceSettings(workspace, item.get(ENABLED).bool(),
        provider, Long.parseLong(item.get(REVISION).n()),
        toInstant(item.get(ENABLED_SINCE)),
        new PersonId(item.get(CHANGED_BY).s()),
        toInstant(item.get(CHANGED_AT)));
  }
}
