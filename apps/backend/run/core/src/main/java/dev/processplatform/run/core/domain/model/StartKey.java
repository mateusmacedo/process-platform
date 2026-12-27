package dev.processplatform.run.core.domain.model;

import java.util.Objects;

/**
 * O valor de uma chave de correlação que a mensagem do Início traz, reservado
 * para uma execução só do processo.
 *
 * <p>
 * WHY: {@code digest} é o resumo do valor, e não o valor: a reserva precisa
 * comparar, e o valor é dado do processo, que não sai da execução dele.
 */
public record StartKey(String processId, String key, String name,
    String digest) {

  public StartKey {
    Texts.require(processId, "o id do processo");
    Texts.require(key, "a chave de correlação");
    Objects.requireNonNull(name, "name");
    Texts.require(digest, "o resumo do valor");
  }
}
