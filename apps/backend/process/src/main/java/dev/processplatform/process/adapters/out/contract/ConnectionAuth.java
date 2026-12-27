package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.core.domain.model.ContractNotice;

/**
 * A autenticação que o contrato pede, em texto para a pessoa: ela se configura
 * na conexão e nunca vira dado do processo.
 *
 * <p>
 * NOTE: a conexão guarda um cabeçalho com um valor secreto. O que ela cobre
 * vale para o contrato inteiro e vira um aviso só; o que ela não cobre é avisado
 * em cada operação.
 */
final class ConnectionAuth {

  private final Set<String> instructions = new LinkedHashSet<>();

  void askForKey(String header) {
    instructions.add("Este serviço pede uma chave no cabeçalho "
        + quoted(header) + ". Configure-a na conexão.");
  }

  void askForToken() {
    instructions.add("Este serviço pede um token fixo (Bearer) no cabeçalho"
        + " \"Authorization\". Configure-o na conexão.");
  }

  void askForPassword() {
    instructions.add("Este serviço pede usuário e senha (Basic) no cabeçalho"
        + " \"Authorization\". Configure-os na conexão.");
  }

  static void tellNotCovered(Collection<String> names,
      OperationNotices notices) {
    notices.add("auth-not-covered", "A operação pede uma autenticação que a"
        + " conexão não cobre: " + quoted(names) + ".");
  }

  List<ContractNotice> notices() {
    return instructions.stream()
        .map(text -> new ContractNotice("auth-on-connection", "", text))
        .toList();
  }
}
