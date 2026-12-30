package dev.processplatform.access.core.application.service;

import dev.processplatform.idempotency.IdempotencyKey;

/**
 * A chave de um comando e a impressão do pedido que a levou.
 *
 * <p>
 * NOTE: o dono do recibo não vem de fora: é a pessoa de quem pede.
 */
public record CommandKey(IdempotencyKey key, String requestHash) {
}
