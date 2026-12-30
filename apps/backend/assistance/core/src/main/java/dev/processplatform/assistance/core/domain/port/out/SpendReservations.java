package dev.processplatform.assistance.core.domain.port.out;

import java.time.Instant;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import io.smallrye.mutiny.Uni;

/**
 * O gasto reservado antes de cada volta e trocado pelo real depois. A reserva
 * que não é trocada conta como gasto.
 *
 * <p>
 * NOTE: a chamada é identificada pela sugestão, pela tentativa de
 * {@code attempted} e por {@code call}, que o serviço numera a partir de 1.
 */
public interface SpendReservations {

  /**
   * Reserva o teto; {@code false} quando ele não cabe no mês do espaço, e nada
   * é gravado.
   */
  Uni<Boolean> reserve(Suggestion attempted, int call, long ceilingMicros,
      Instant at);

  /** Troca o teto pelo custo real. Repetir não muda nada. */
  Uni<Void> settle(Suggestion attempted, int call, long costMicros,
      Instant at);
}
