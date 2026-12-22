package dev.processplatform.process.core.domain.port.out;

import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.ConnectionSecret;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O cofre dos segredos das conexões (ADR 0044): um segredo por conexão, que o
 * serviço só escreve e apaga; quem lê é o worker que faz a chamada.
 *
 * <p>
 * NOTE: {@code store} cria o segredo ou troca o valor do que já existe;
 * {@code remove} apaga sem janela de recuperação e não falha quando o segredo
 * já não existe. Nenhum dos dois põe o valor em log nem em mensagem de erro.
 */
public interface ConnectionSecrets {

  Uni<Void> store(WorkspaceId workspace, ConnectionId connection,
      ConnectionSecret secret);

  Uni<Void> remove(WorkspaceId workspace, ConnectionId connection);
}
