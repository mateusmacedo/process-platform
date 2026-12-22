package dev.processplatform.board.persistence;

import java.util.Objects;

/**
 * NOTE: {@code result} é o quadro, a coluna, o tipo de cartão, o cartão, o
 * comentário, o anexo ou a versão do vínculo como o comando o gravou, e
 * {@code null} quando o comando apagou o recurso.
 */
public record Receipt(String requestHash, Outcome outcome, Object result) {

  public Receipt {
    Objects.requireNonNull(requestHash, "requestHash");
    Objects.requireNonNull(outcome, "outcome");
  }

  public boolean answers(String hash) {
    return requestHash.equals(hash);
  }

  public <T> T result(Class<T> type) {
    return type.cast(result);
  }
}
