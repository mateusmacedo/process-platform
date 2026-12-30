package dev.processplatform.access.core.domain.port.out;

import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: para o comando cujo efeito é inteiro no provedor de identidade, sem outra
 * gravação que leve o recibo. {@code save} falha com {@link ReceiptContended}
 * quando a chave já tem recibo válido.
 */
public interface CommandReceipts extends Receipts {

  Uni<Void> save(NewReceipt receipt);
}
