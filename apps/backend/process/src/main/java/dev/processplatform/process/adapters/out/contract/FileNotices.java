package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.core.domain.model.ContractNotice;

/** Os avisos do arquivo inteiro, que não são de uma operação só. */
final class FileNotices {

  private final List<ContractNotice> found = new ArrayList<>();

  void add(String code, String message) {
    found.add(new ContractNotice(code, "", message));
  }

  void addAll(List<ContractNotice> notices) {
    found.addAll(notices);
  }

  void addServerIgnored() {
    add(OperationNotices.SERVER_IGNORED,
        "O endereço do servidor no arquivo não é usado: a conexão diz o"
            + " destino. Se ele tem um caminho, como /v1, ponha-o na"
            + " conexão.");
  }

  void addOtherMethods(int operations) {
    if (operations > 0) {
      add("method-not-supported",
          "Operações que ficaram de fora por usar um método que a chamada não"
              + " faz: " + operations
              + ". Ela faz GET, HEAD, POST, PUT, PATCH e DELETE.");
    }
  }

  List<ContractNotice> found() {
    return List.copyOf(found);
  }
}
