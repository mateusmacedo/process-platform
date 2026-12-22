package dev.processplatform.run.worker.adapters.in.engine;

/** Quantas execuções encerradas a atividade leu e quantas corrigiu. */
public record ReconcileReport(int checked, int corrected) {
}
