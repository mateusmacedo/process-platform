package dev.processplatform.run.worker.adapters.in.engine;

/**
 * O resultado de uma rodada do reconciliador: até onde ela conferiu (o
 * instante em ISO-8601, de onde a rodada seguinte parte), quantas execuções
 * encerradas ela leu e quantas projeções corrigiu.
 */
public record ReconcileRound(String checkedUntil, int checked,
    int corrected) {
}
