package dev.processplatform.run.worker.adapters.in.engine;

/**
 * A conexão do espaço que a atividade lê no {@code process} antes de agendar
 * a atividade do worker Go (ADR 0044).
 */
public record ConnectionRequest(String workspaceId, String connectionId) {
}
