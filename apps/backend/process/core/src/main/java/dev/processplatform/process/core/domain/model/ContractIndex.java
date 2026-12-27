package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.ServiceContract;

/**
 * As operações de um arquivo, na ordem dele, com as que não podem ser
 * importadas e o motivo de cada uma.
 */
public record ContractIndex(ServiceContract.Source source,
    List<ContractOperation> operations,
    List<ContractNotice> notices) implements ContractReading {

  /** O maior número de operações que um arquivo pode ter. */
  public static final int MAX_OPERATIONS = 1000;

  public ContractIndex {
    Objects.requireNonNull(source, "source");
    operations = List.copyOf(operations);
    notices = List.copyOf(notices);
  }

  /**
   * Recusa o arquivo sem operação ou com operações demais.
   *
   * <p>
   * WHY: é conferido pela contagem, antes de cada operação ser examinada, para
   * um arquivo pequeno com muitas operações não ocupar o serviço.
   */
  public static void requireReadableCount(int operations) {
    if (operations == 0) {
      throw new InvalidContract(InvalidContract.Code.WITHOUT_OPERATIONS,
          "O arquivo não tem nenhuma operação para importar.");
    }
    if (operations > MAX_OPERATIONS) {
      throw new InvalidContract(InvalidContract.Code.TOO_MANY_OPERATIONS,
          "O arquivo tem mais de " + MAX_OPERATIONS
              + " operações. Divida o contrato em arquivos menores.");
    }
  }
}
