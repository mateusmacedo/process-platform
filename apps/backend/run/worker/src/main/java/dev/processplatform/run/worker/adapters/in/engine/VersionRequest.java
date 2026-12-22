package dev.processplatform.run.worker.adapters.in.engine;

/** A versão publicada que a atividade carrega, no workspace da execução. */
public record VersionRequest(String workspaceId, String processId,
    int version) {
}
