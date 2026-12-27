package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/**
 * O arquivo de contrato que não pode ser importado.
 *
 * <p>
 * NOTE: o código é estável e a mensagem é segura para exibir: ela diz o que
 * fazer e nunca cita o conteúdo do arquivo. Por isso a falha da biblioteca de
 * leitura também não vai junto, nem como causa.
 */
public final class InvalidContract extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public enum Code {
    /** Nada no arquivo diz de que formato ele é. */
    FORMAT_UNKNOWN("contract_format_unknown"),
    /** O formato é conhecido, e a plataforma não o importa. */
    FORMAT_NOT_SUPPORTED("contract_format_not_supported"),
    /** O texto do arquivo está quebrado ou passa dos limites de leitura. */
    NOT_READABLE("contract_not_readable"),
    WITHOUT_OPERATIONS("contract_without_operations"),
    TOO_MANY_OPERATIONS("contract_too_many_operations"),
    /** A escolha tem operação que o arquivo não tem ou que não é aceita. */
    SELECTION_INVALID("contract_selection_invalid"),
    TOO_LARGE("contract_too_large");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  private final Code code;

  public InvalidContract(Code code, String message) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
  }

  public Code code() {
    return code;
  }
}
