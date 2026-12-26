package dev.processplatform.board.core.domain.model;

/**
 * Por que uma ocorrência não virou cartão. O código é estável: fica gravado
 * no vínculo com a quantidade e o instante da última, e o painel tem o texto
 * de cada um.
 */
public enum OccurrenceRefusal {
  /** O vínculo saiu do quadro depois que o evento ocorreu. */
  BINDING_REMOVED("binding_removed"),
  /** Outra versão do vínculo entrou em uso depois que o evento ocorreu. */
  BINDING_VERSION_REPLACED("binding_version_replaced"),
  /** O Início da ocorrência não é um dos que a versão do vínculo espera. */
  START_NOT_IN_BINDING("start_not_in_binding"),
  /** Um processo disparou o outro além do limite da cadeia. */
  CHAIN_LIMIT("automation_chain_limit"),
  /** A coluna em que o cartão nasceria saiu do quadro. */
  COLUMN_REMOVED("column_removed"),
  /** A coluna em que o cartão nasceria está travada. */
  COLUMN_LOCKED("column_locked");

  private final String code;

  OccurrenceRefusal(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }
}
