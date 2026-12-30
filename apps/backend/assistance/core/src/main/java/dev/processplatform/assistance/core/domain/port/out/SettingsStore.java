package dev.processplatform.assistance.core.domain.port.out;

import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipt;
import dev.processplatform.idempotency.ReceiptScope;
import io.smallrye.mutiny.Uni;

/** Guarda a configuração da operação assistida de cada workspace. */
public interface SettingsStore {

  /** A configuração do espaço; a de quem nunca mexeu nela vem desligada. */
  Uni<AssistanceSettings> of(WorkspaceId workspace);

  /** O recibo de uma gravação já feita com a chave, ou item nulo. */
  Uni<Receipt> receiptOf(WorkspaceId workspace, ReceiptScope scope);

  /**
   * Grava a mudança e o recibo dela juntos, se a revisão gravada ainda for a
   * anterior à da mudança; falha com {@code precondition_failed} quando outra
   * pessoa mudou antes.
   */
  Uni<Void> save(AssistanceSettings changed, NewReceipt receipt);
}
