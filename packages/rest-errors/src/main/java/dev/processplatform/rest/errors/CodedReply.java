package dev.processplatform.rest.errors;

/**
 * Um corpo de resposta de erro que diz qual regra recusou o pedido. O
 * {@link ErrorResponse} já é um; o serviço que tem um corpo próprio o implementa
 * para o código dele também ir para a linha do pedido e para a medida
 * ({@link RefusedRequests}).
 *
 * <p>
 * NOTE: {@code code} não começa por {@code get}, e por isso não entra no JSON.
 */
public interface CodedReply {

  String code();
}
