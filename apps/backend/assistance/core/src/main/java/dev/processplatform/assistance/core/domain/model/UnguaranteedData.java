package dev.processplatform.assistance.core.domain.model;

/**
 * O dado que a condição de um ramo lê de um bloco que pode não ter rodado no
 * caminho até a decisão. Sem o dado, a escolha fica com uma pessoa.
 *
 * @param nodeId
 *          a decisão
 * @param branchId
 *          o ramo com a condição
 * @param dataNodeId
 *          o bloco que deixa o dado
 * @param dataKey
 *          a chave do dado
 */
public record UnguaranteedData(String nodeId, String branchId,
    String dataNodeId, String dataKey) {
}
