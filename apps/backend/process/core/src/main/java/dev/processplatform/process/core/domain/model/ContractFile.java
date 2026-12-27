package dev.processplatform.process.core.domain.model;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * O arquivo que descreve um serviço de fora, como a pessoa o enviou.
 *
 * <p>
 * NOTE: o nome só vira título quando o formato não traz um. Nem ele nem o
 * conteúdo são gravados ou vão ao log: o arquivo é de quem envia e pode ter
 * segredo.
 */
public record ContractFile(String name, String content, Kind kind) {

  /** Como o arquivo é lido. */
  public enum Kind {
    /** Um contrato, com as operações do serviço. */
    CONTRACT,
    /** Um exemplo de JSON, que descreve uma mensagem só. */
    JSON_EXAMPLE
  }

  private static final int MAX_MEBIBYTES = 2;
  private static final int BYTES_IN_MEBIBYTE = 1024 * 1024;

  /** O maior arquivo aceito, em bytes. */
  public static final int MAX_BYTES = MAX_MEBIBYTES * BYTES_IN_MEBIBYTE;

  public ContractFile {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(content, "content");
    Objects.requireNonNull(kind, "kind");
  }

  /** Recusa o arquivo maior que o limite, antes de qualquer leitura. */
  public void requireReadableSize() {
    if (content.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
      throw new InvalidContract(InvalidContract.Code.TOO_LARGE,
          "O arquivo tem mais de " + MAX_MEBIBYTES + " MB.");
    }
  }
}
