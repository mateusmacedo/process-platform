package dev.processplatform.assistance.consumer.evaluation;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import io.smallrye.mutiny.Uni;

/**
 * A reserva do portão da volta feita no livro-caixa: o portão só envia a volta
 * depois de a reserva estar no arquivo.
 */
final class LedgerReservations implements SpendReservations {

  private final SpendLedger ledger;
  private final String model;
  private final String caseId;
  private final Map<String, Integer> reserved = new HashMap<>();
  private final Set<String> unpriced = new HashSet<>();
  private boolean refused;

  LedgerReservations(SpendLedger ledger, String model, String caseId) {
    this.ledger = ledger;
    this.model = model;
    this.caseId = caseId;
  }

  /**
   * Por que o modelo não pode seguir para o próximo caso, ou vazio.
   *
   * <p>
   * WHY: a volta sem custo informado segura a reserva inteira no livro-caixa.
   * Fornecedor fora do ar, em limite ou com erro repetido gastaria o teto em
   * reservas, sem uma resposta sequer.
   */
  Optional<String> stopReason() {
    if (refused) {
      return Optional.of("o livro-caixa recusou uma volta de " + model);
    }
    return unpriced.isEmpty()
        ? Optional.empty()
        : Optional.of("uma volta de " + model + " em " + caseId
            + " terminou sem custo informado");
  }

  @Override
  public Uni<Boolean> reserve(Suggestion attempted, int call,
      long ceilingMicros, Instant at) {
    return Uni.createFrom().item(() -> {
      OptionalInt turn = onLedger(ceilingMicros);
      turn.ifPresent(position -> {
        reserved.put(keyOf(attempted, call), position);
        unpriced.add(keyOf(attempted, call));
      });
      refused |= turn.isEmpty();
      return turn.isPresent();
    });
  }

  private OptionalInt onLedger(long ceilingMicros) {
    try {
      return ledger.reserve(model, caseId, ceilingMicros);
    } catch (SpendRefused failed) {
      refused = true;
      throw failed;
    }
  }

  @Override
  public Uni<Void> settle(Suggestion attempted, int call, long costMicros,
      Instant at) {
    return Uni.createFrom().item(() -> {
      String key = keyOf(attempted, call);
      if (ledger.settle(reserved.get(key), costMicros)) {
        unpriced.remove(key);
      }
      return null;
    });
  }

  private static String keyOf(Suggestion attempted, int call) {
    return attempted.attempts() + "/" + call;
  }
}
