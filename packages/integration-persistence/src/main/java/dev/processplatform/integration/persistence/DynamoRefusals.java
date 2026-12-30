package dev.processplatform.integration.persistence;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import dev.processplatform.integration.core.IntegrationError;
import software.amazon.awssdk.services.dynamodb.model.CancellationReason;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

/**
 * Traduz a transação cancelada para o erro de domínio da condição que falhou,
 * pela posição do item na transação (ADR 0032).
 *
 * <p>
 * WHY: a transação do DynamoDB diz qual item falhou, pela posição, e não pelo
 * nome. Sem o mapa por posição, uma falha de condição sem dono vira erro
 * interno, e o cliente nunca recebe a recusa certa.
 */
final class DynamoRefusals {

  private static final String CONDITION_FAILED = "ConditionalCheckFailed";

  private DynamoRefusals() {
  }

  static boolean conditionFailed(TransactionCanceledException canceled,
      int position) {
    List<CancellationReason> reasons = canceled.cancellationReasons();
    return position < reasons.size()
        && CONDITION_FAILED.equals(reasons.get(position).code());
  }

  static Throwable refusal(TransactionCanceledException canceled,
      Map<Integer, Supplier<IntegrationError>> byPosition) {
    List<CancellationReason> reasons = canceled.cancellationReasons();
    for (int position = 0; position < reasons.size(); position++) {
      Supplier<IntegrationError> refusal = byPosition.get(position);
      if (refusal != null
          && CONDITION_FAILED.equals(reasons.get(position).code())) {
        return refusal.get();
      }
    }
    return canceled;
  }
}
