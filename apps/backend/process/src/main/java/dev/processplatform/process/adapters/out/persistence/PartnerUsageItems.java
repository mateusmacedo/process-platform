package dev.processplatform.process.adapters.out.persistence;

import java.util.HashMap;
import java.util.Map;

import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PartnerUse;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O índice de uso do parceiro: um item por versão publicada que o cita, na
 * partição do parceiro, no molde do uso das conexões (ADR 0044).
 *
 * <p>
 * NOTE: {@code inUse} existe só no parceiro que alguma versão publicada cita; a
 * publicação o grava na mesma transação do item de uso, e a remoção exige que
 * ele não exista. A versão publicada antes deste índice não tem item nenhum, e
 * conta como quem não usa parceiro.
 */
final class PartnerUsageItems {

  static final String IN_USE = "inUse";
  private static final String PROCESS_ID = "processId";
  private static final String VERSION = "version";

  private PartnerUsageItems() {
  }

  /** O item que diz que a versão {@code number} do processo cita o parceiro. */
  static Map<String, AttributeValue> usage(WorkspaceId workspace,
      PartnerId partner, ProcessId process, int number) {
    Map<String, AttributeValue> item = new HashMap<>(ProcessTable.keyOf(
        ProcessTable.partner(workspace, partner),
        ProcessTable.usage(process, number)));
    item.put(PROCESS_ID, Attributes.text(process.value()));
    item.put(VERSION, Attributes.number(number));
    return item;
  }

  static PartnerUse use(Map<String, AttributeValue> item) {
    return new PartnerUse(new ProcessId(Attributes.text(item, PROCESS_ID)),
        (int) Attributes.number(item, VERSION));
  }
}
