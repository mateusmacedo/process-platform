package dev.processplatform.process.core.application.service;

import java.util.Objects;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.PersonId;

/**
 * A chave de um comando, os resumos do pedido que a levou e o aviso de que a
 * resposta saiu do recibo.
 *
 * <p>
 * NOTE: o dono do recibo não vem de fora: é a pessoa de quem pede.
 */
public record CommandKey(IdempotencyKey key, String requestHash,
    String pathHash, Runnable replayed) {

  public CommandKey {
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(requestHash, "requestHash");
    Objects.requireNonNull(pathHash, "pathHash");
    Objects.requireNonNull(replayed, "replayed");
  }

  CommandContext contextOf(PersonId actor) {
    return new CommandContext(actor, key, requestHash, pathHash);
  }
}
