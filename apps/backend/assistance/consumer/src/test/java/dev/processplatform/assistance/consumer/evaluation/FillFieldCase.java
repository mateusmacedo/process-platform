package dev.processplatform.assistance.consumer.evaluation;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.assistance.core.domain.model.FillSource;

/**
 * O caso de referência de "Ajudar a preencher" (F-01): as fontes de cada
 * rodada, o roteiro e o que se espera do valor. Só dado sintético.
 */
record FillFieldCase(String id, String intent, String field, String text,
    List<Round> rounds) {

  /**
   * NOTE: {@code expect} é o do roteiro fixo, exato; {@code accept} é o que se
   * aceita de um modelo, que escreve com as palavras dele.
   */
  record Round(String id, List<FillSource> sources, List<Turn> script,
      Expectation expect,
      EvaluationCase.Expectation accept) {

    @Override
    public String toString() {
      return "rodada " + id;
    }
  }

  record Turn(List<Call> calls) {
  }

  record Call(String name, Map<String, Object> arguments) {
  }

  record Expectation(boolean hasValue, boolean hasLimitation,
      List<String> valueExcludes) {
  }

  static FillFieldCase read() {
    try (InputStream file = FillFieldCase.class
        .getResourceAsStream("/evaluation/cases/F-01.json")) {
      return new ObjectMapper().readValue(file, FillFieldCase.class);
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }
}
