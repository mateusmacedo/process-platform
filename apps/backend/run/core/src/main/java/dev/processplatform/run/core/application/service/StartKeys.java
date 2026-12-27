package dev.processplatform.run.core.application.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.PublishedGraphs;
import dev.processplatform.process.graph.domain.model.RunEffect.CorrelationUpdated;
import dev.processplatform.process.graph.domain.model.RunEffect.KeyOrigin;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.domain.model.StartKey;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.StartableProcess;

/**
 * As chaves de correlação que a mensagem do Início preenche na execução.
 *
 * <p>
 * WHY: quem as calcula é o próprio interpretador, começando a execução sem
 * gravar nada: a reserva e a execução leem a chave do mesmo jeito. A que a
 * mensagem não traz não entra aqui, e a execução a mostra como problema do
 * Início.
 */
final class StartKeys {

  private StartKeys() {
  }

  static List<StartKey> of(StartableProcess process,
      StartOccurrence occurrence, ExpressionEngine expressions) {
    if (occurrence.start().trigger() != EventDefinition.Type.MESSAGE) {
      return List.of();
    }
    RunLevel plan = RunLevel.withChildRuns(process.graph(),
        PublishedGraphs.none(), process.semantics());
    InterpreterResult began = new Interpreter(expressions).start(plan,
        occurrence.point());
    return began instanceof InterpreterResult.Accepted accepted
        ? learnedAt(occurrence, accepted)
        : List.of();
  }

  private static List<StartKey> learnedAt(StartOccurrence occurrence,
      InterpreterResult.Accepted began) {
    String processId = occurrence.binding().process().processId();
    return began.effects().stream()
        .filter(CorrelationUpdated.class::isInstance)
        .map(CorrelationUpdated.class::cast)
        .filter(update -> update.origin() == KeyOrigin.RECEIVED)
        .filter(update -> update.step().equals(occurrence.start().node()))
        .flatMap(update -> valueOf(update, began.state().keys())
            .map(value -> new StartKey(processId, update.key(),
                update.keyName(), digestOf(value.values())))
            .stream())
        .toList();
  }

  private static Optional<RunKeyValue> valueOf(CorrelationUpdated update,
      List<RunKeyValue> keys) {
    return keys.stream()
        .filter(value -> value.owner().equals(update.owner())
            && value.key().equals(update.key()))
        .findFirst();
  }

  /**
   * NOTE: o tamanho antes de cada texto separa os valores: dois conjuntos
   * diferentes não formam o mesmo texto.
   */
  private static String digestOf(Map<String, Object> values) {
    StringBuilder text = new StringBuilder();
    new TreeMap<>(values).forEach((property, value) -> {
      appendTo(text, property);
      appendTo(text, String.valueOf(value));
    });
    try {
      byte[] hash = MessageDigest.getInstance("SHA-256")
          .digest(text.toString().getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash);
    } catch (NoSuchAlgorithmException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  private static void appendTo(StringBuilder text, String part) {
    text.append(part.length()).append(':').append(part);
  }
}
