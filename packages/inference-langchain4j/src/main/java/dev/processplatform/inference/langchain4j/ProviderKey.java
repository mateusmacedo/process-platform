package dev.processplatform.inference.langchain4j;

import io.smallrye.mutiny.Uni;

/**
 * A chave do fornecedor. Quem implementa guarda o cache do segredo.
 *
 * <p>
 * NOTE: a falha do {@code Uni} e o valor vazio viram volta
 * {@code MISCONFIGURED}.
 */
public interface ProviderKey {

  Uni<String> value();

  /** O fornecedor recusou a chave: a próxima leitura vai à origem. */
  void invalidate();
}
