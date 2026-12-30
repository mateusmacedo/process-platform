package dev.processplatform.idempotency;

/** NOTE: o {@code owner} é composto pelo serviço que usa a chave. */
public record ReceiptScope(String owner, IdempotencyKey key) {
}
