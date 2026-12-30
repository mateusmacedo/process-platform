package dev.processplatform.idempotency;

import java.time.Duration;

import io.smallrye.mutiny.Uni;

/** NOTE: {@code find} emite {@code null} sem recibo ou com o recibo vencido. */
public interface Receipts {

  Duration DEFAULT_LIFETIME = Duration.ofHours(24);

  Uni<Receipt> find(ReceiptScope scope);
}
