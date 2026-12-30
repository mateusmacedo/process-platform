package dev.processplatform.run.core.domain.port.out;

import java.time.Instant;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.Receipts;
import io.smallrye.mutiny.Uni;

/**
 * Os recibos das gravações de migração com chave. A mudança que grava um plano
 * ou um lote leva o recibo na mesma transação, pela porta dela; aqui ficam o
 * recibo sem mudança e a troca do resultado.
 */
public interface MigrationReceipts extends Receipts {

  /** Grava o recibo; falha com conflito se a chave já tem um válido. */
  Uni<Void> record(NewReceipt receipt, Instant at);

  /** Troca o resultado do recibo do mesmo pedido pelo definitivo. */
  Uni<Void> complete(NewReceipt receipt, Instant at);
}
