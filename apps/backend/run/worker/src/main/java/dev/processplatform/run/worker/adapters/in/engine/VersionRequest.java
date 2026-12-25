package dev.processplatform.run.worker.adapters.in.engine;

/**
 * A versão publicada que a atividade carrega, no workspace da execução, com a
 * execução e a correlação de quem a pede.
 *
 * <p>
 * NOTE: {@code runId} falta ({@code null}) na leitura da migração, que não é
 * de uma execução só, e os dois faltam no histórico anterior a eles.
 */
public record VersionRequest(String workspaceId, String processId,
    int version, String runId, String correlationId)
    implements
      CorrelatedInput {
}
