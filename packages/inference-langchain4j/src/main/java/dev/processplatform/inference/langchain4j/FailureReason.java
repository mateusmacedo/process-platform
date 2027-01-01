package dev.processplatform.inference.langchain4j;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;
import java.util.Set;

/**
 * O motivo que a OpenAI dá para a falha, de uma lista fechada:
 * developers.openai.com/api/docs/guides/error-codes.
 *
 * <p>
 * NOTE: código fora da lista vira {@value #OTHER}, porque o valor vem de fora e
 * vai para o log.
 */
final class FailureReason {

  static final String OTHER = "other";

  // WHY: dependem de quem administra a conta, e repetir o pedido não resolve.
  private static final Set<String> BILLING = Set.of(
      "credit_balance_exhausted", "organization_spend_limit_exceeded",
      "project_spend_limit_exceeded", "api_key_spend_limit_exceeded",
      "organization_usage_limit_exceeded", "billing_not_active",
      "insufficient_quota");

  private static final Set<String> TRANSIENT = Set.of("server_error",
      "rate_limit_exceeded");

  private FailureReason() {
  }

  /** O motivo do corpo de uma resposta de erro ou de um evento de falha. */
  static String of(String json) {
    return Json.tree(json).map(FailureReason::of).orElse(OTHER);
  }

  static String of(JsonNode failure) {
    String code = errorOf(failure).path("code").asText();
    return isBilling(code) || TRANSIENT.contains(code) ? code : OTHER;
  }

  static boolean isBilling(String reason) {
    return BILLING.contains(reason);
  }

  // WHY: o response.failed traz o erro dentro da resposta, o corpo HTTP o traz
  // em error, e o evento error é o próprio erro.
  private static JsonNode errorOf(JsonNode failure) {
    return Optional.of(failure.path("response").path("error"))
        .filter(JsonNode::isObject)
        .or(() -> Optional.of(failure.path("error"))
            .filter(JsonNode::isObject))
        .orElse(failure);
  }
}
