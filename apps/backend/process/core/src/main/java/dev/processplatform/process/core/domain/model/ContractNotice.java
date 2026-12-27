package dev.processplatform.process.core.domain.model;

import java.util.Objects;

/**
 * O que a pessoa precisa saber antes de importar: algo do arquivo que ficou de
 * fora, mudou de nome ou depende dela.
 *
 * <p>
 * NOTE: {@code path} diz a operação e o campo, e fica vazio no aviso que vale
 * para o arquivo inteiro. O aviso cita nomes do contrato, nunca um valor.
 */
public record ContractNotice(String code, String path, String message) {

  public ContractNotice {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(path, "path");
    Objects.requireNonNull(message, "message");
  }
}
