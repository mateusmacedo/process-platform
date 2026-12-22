package dev.processplatform.integration.core.domain.port.out;

import dev.processplatform.integration.core.domain.model.MachineClient;
import io.smallrye.mutiny.Uni;

/**
 * O app client de máquina do Cognito, um por integração de entrada. O adaptador
 * usa o escopo que recebe de configuração e não guarda o segredo em lugar
 * nenhum
 * além da resposta da criação.
 */
public interface MachineClients {

  /**
   * Cria o client com o nome e o escopo de ingestão, e devolve o segredo uma vez.
   */
  Uni<MachineClient> create(String name, String scope);

  /** Apaga o client; não falha quando ele já não existe. */
  Uni<Void> delete(String clientId);
}
