package dev.processplatform.process.core.domain.model;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.ServiceContract;

/**
 * As operações escolhidas de um arquivo, já como definições do processo: a
 * interface, as mensagens, as estruturas, os erros, o contrato com os vínculos
 * e o ponto de acesso sem conexão.
 *
 * <p>
 * NOTE: os ids das definições só valem dentro da proposta, onde ligam uma à
 * outra; quem a aplica ao processo dá os definitivos. O exemplo de JSON traz só
 * a mensagem e a estrutura dela.
 */
public record ContractProposal(ServiceContract.Source source,
    Declarations declarations, List<ContractNotice> notices,
    Counts counts) implements ContractReading {

  /** O que a leitura encontrou, em números, para o registro da operação. */
  public record Counts(int operations, int chosen, int externalReferences) {
  }

  public ContractProposal {
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(declarations, "declarations");
    Objects.requireNonNull(counts, "counts");
    notices = List.copyOf(notices);
  }
}
