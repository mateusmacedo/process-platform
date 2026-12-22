package dev.processplatform.run.worker.adapters.in.engine;

/**
 * A execução filha que a atividade grava antes de o workflow filho começar
 * (ADR 0043): a mãe e a ativação de origem, o id da filha, a versão chamada,
 * a chave da gravação e a correlação da mãe.
 */
public record ChildRecord(String workspaceId, String parentRunId,
    String parentActivationId, String childRunId, String processId,
    int processVersion, String key, String correlationId) {
}
