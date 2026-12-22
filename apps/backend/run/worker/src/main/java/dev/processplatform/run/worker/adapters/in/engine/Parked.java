package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import dev.processplatform.process.graph.domain.model.RunEffect;

/**
 * O resto de um passo à espera da resposta do {@code board} a um marco: a
 * ativação e a chave do marco, a etapa que o alcançou, a causa do trecho que
 * o pediu e os efeitos que vêm depois dele, na ordem. O incidente da espera
 * por vaga vencida também o guarda ({@link Incidents}).
 */
record Parked(String activation, String milestone, String step,
    String stepName, String cause, List<RunEffect> rest) {
}
