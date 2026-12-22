package dev.processplatform.run.worker.adapters.in.engine;

/**
 * O resultado de uma rodada do reconciliador de migrações, para o Temporal
 * guardar.
 */
public record MigrationRound(int checked, int advanced, int failed) {
}
