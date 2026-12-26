package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Um candidato da etapa aberta com as expressões dele já calculadas: o que
 * perguntar ao diretório do workspace.
 *
 * <p>
 * NOTE: {@code values} são os ids, os nomes ou os e-mails que a expressão deu,
 * ou o id do desenho, e vêm vazios no responsável do cartão e no candidato com
 * problema. {@code sameUnitAs} é a pessoa do recorte, e falta ({@code null})
 * sem ele. {@code problem} falta quando tudo serviu; {@link Problem#OVER_LIMIT}
 * vem com os primeiros valores.
 */
public record CandidateLookup(StepCandidate candidate, List<String> values,
    String sameUnitAs, Problem problem) {

  /** WHY: são os limites de cada referência na consulta do {@code access}. */
  public static final int MAX_VALUES = 20;
  public static final int MAX_VALUE_LENGTH = 320;

  private static final String NOT_REFERENCES = "o resultado precisa ser um "
      + "texto preenchido ou uma lista de textos preenchidos";
  private static final String NOT_A_PERSON = "o resultado precisa ser o id ou "
      + "o e-mail de uma pessoa";

  /** Por que a expressão não disse quem é, com o nome que vai para fora. */
  public enum Problem {
    EXPRESSION_FAILED("expression_failed"),
    INVALID_RESULT("invalid_result"),
    OVER_LIMIT("over_limit");

    private final String value;

    Problem(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public CandidateLookup {
    Objects.requireNonNull(candidate, "candidate");
    values = List.copyOf(values);
  }

  /** Por que o resultado não diz quem recebe; vazio quando ele serve. */
  public static Optional<String> valuesProblem(Object result) {
    List<?> items = result instanceof List<?> list ? list : List.of(result);
    boolean serves = !items.isEmpty()
        && items.stream().allMatch(CandidateLookup::isReference);
    return serves ? Optional.empty() : Optional.of(NOT_REFERENCES);
  }

  /** Por que o resultado não é a pessoa do recorte; vazio quando ele serve. */
  public static Optional<String> personProblem(Object result) {
    return isReference(result) ? Optional.empty() : Optional.of(NOT_A_PERSON);
  }

  private static boolean isReference(Object item) {
    return item instanceof String text && !Names.isBlank(text)
        && Names.trim(text).length() <= MAX_VALUE_LENGTH;
  }
}
