package dev.processplatform.assistance.consumer.evaluation;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * O caso de referência de "Descrever processo" (D-01): o texto, as respostas de
 * cada rodada, o roteiro e o que se espera da proposta.
 *
 * <p>
 * NOTE: o roteiro escreve só os argumentos que dizem algo; a forma de cada
 * ferramenta completa os outros.
 */
record DescribeProcessCase(String id, String intent, String design,
    String text, List<Round> rounds) {

  /**
   * NOTE: {@code expect} é o do roteiro fixo, exato; {@code accept} é o que se
   * aceita de um modelo, que escreve com as palavras dele.
   */
  record Round(String id, List<Given> answers, List<Turn> script,
      Expectation expect,
      EvaluationCase.Expectation accept) {

    @Override
    public String toString() {
      return "rodada " + id;
    }
  }

  record Given(String question, String answer) {
  }

  record Turn(List<Call> calls) {
  }

  record Call(String name, Map<String, Object> arguments) {
  }

  record Expectation(String status, List<String> stepKinds,
      List<Operation> operations, int minQuestions, int maxQuestions,
      List<String> questionContains, List<String> questionExcludes,
      List<String> understandingContains) {
  }

  record Operation(String type, Map<String, Object> matches) {
  }

  static DescribeProcessCase read() {
    try (InputStream file = DescribeProcessCase.class
        .getResourceAsStream("/evaluation/cases/D-01.json")) {
      return new ObjectMapper().readValue(file, DescribeProcessCase.class);
    } catch (IOException unreadable) {
      throw new UncheckedIOException(unreadable);
    }
  }
}
