package dev.processplatform.run.core.domain.model;

import java.util.Arrays;
import java.util.Objects;

/**
 * Um candidato da tarefa, já resolvido pelo workflow
 * ({@code task.dispatched.v1}): uma pessoa, um papel do workspace, um grupo,
 * um cargo ou uma unidade do diretório, pelo id. O responsável do cartão
 * chega aqui como a pessoa dele.
 */
public record TaskCandidate(Kind kind, String id) {

  /** As formas do candidato, com o nome que a mensagem leva. */
  public enum Kind {
    PERSON("person"),
    ROLE("role"),
    GROUP("group"),
    POSITION("position"),
    UNIT("unit");

    private final String value;

    Kind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    /** A forma pelo nome que a mensagem leva. */
    public static Kind of(String value) {
      return Arrays.stream(values()).filter(kind -> kind.value.equals(value))
          .findFirst().orElseThrow(() -> new IllegalArgumentException(
              "candidato desconhecido: " + value));
    }
  }

  public TaskCandidate {
    Objects.requireNonNull(kind, "kind");
    Texts.require(id, "o id do candidato");
  }
}
