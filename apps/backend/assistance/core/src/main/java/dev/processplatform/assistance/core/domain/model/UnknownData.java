package dev.processplatform.assistance.core.domain.model;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A chave que a proposta citou e que não existe no desenho, para a pessoa saber
 * o que faltou.
 *
 * <p>
 * INVARIANT: é texto do modelo. Só vai para a sugestão e para a resposta a quem
 * a pediu, e nunca para log, medida ou trace.
 */
public record UnknownData(String key) {

  static final int LONGEST = 120;

  public UnknownData {
    Objects.requireNonNull(key, "key");
  }

  /** O dado citado nos argumentos de uma operação, quando ela cita um. */
  public static Optional<UnknownData> citedIn(Map<String, Object> operation) {
    if (!(operation.get(ContractFields.DATA_KEY) instanceof String key)
        || key.isBlank()) {
      return Optional.empty();
    }
    String cited = key.strip();
    return Optional.of(new UnknownData(
        cited.substring(0, Math.min(LONGEST, cited.length()))));
  }

  @Override
  public String toString() {
    return "UnknownData[present]";
  }
}
