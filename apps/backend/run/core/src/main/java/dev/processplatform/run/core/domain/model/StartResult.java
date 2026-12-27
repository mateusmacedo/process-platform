package dev.processplatform.run.core.domain.model;

/** No que deu uma ocorrência de Início, com o nome estável de cada resultado. */
public enum StartResult {
  /** O cartão foi pedido ao quadro. */
  FIRED("fired"),
  /** Outra entrega da mesma ocorrência já tinha pedido o cartão. */
  REPEATED("repeated"),
  /** A ocorrência não pode iniciar o processo ({@link StartRefusal}). */
  REFUSED("refused"),
  /** Outra execução aberta já tem a chave que a mensagem traz. */
  HELD("held");

  private final String value;

  StartResult(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
