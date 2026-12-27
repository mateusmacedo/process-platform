package dev.processplatform.process.core.domain.port.out;

import java.util.Set;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.InvalidContract;

/**
 * Lê um contrato de serviço enviado como arquivo; o que não pode ser lido é
 * recusado com {@link InvalidContract}.
 *
 * <p>
 * NOTE: a leitura é só cálculo sobre o texto recebido, sem disco nem rede: um
 * endereço citado no arquivo nunca é buscado. Por isso a porta é síncrona.
 */
public interface ServiceContracts {

  /**
   * As operações do arquivo. Cada uma é examinada por inteiro, porque o motivo
   * de não poder ser importada depende das estruturas dela, mas nenhuma
   * estrutura sai na resposta.
   */
  ContractIndex list(ContractFile file);

  /**
   * As operações escolhidas, pelas chaves que {@link #list} deu, com mensagens,
   * estruturas e vínculos. O exemplo de JSON não tem operações e ignora a
   * escolha.
   */
  ContractProposal propose(ContractFile file, Set<String> sourceKeys);
}
