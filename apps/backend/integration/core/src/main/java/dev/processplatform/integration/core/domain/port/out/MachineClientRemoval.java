package dev.processplatform.integration.core.domain.port.out;

import io.smallrye.mutiny.Uni;

/**
 * A remoção de um app client de máquina, separada da criação para quem só apaga
 * não precisar saber criar.
 */
public interface MachineClientRemoval {

  /**
   * Apaga o client. Não falha quando ele já não existe no provedor, e falha
   * quando não dá para confirmar isso.
   */
  Uni<Void> delete(String clientId);
}
