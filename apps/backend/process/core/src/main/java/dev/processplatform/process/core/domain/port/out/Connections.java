package dev.processplatform.process.core.domain.port.out;

import java.util.List;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.Connection;
import dev.processplatform.process.core.domain.model.ConnectionId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As conexões de cada workspace (ADR 0044).
 *
 * <p>
 * NOTE: {@code find} emite {@code null} quando a conexão não existe no
 * workspace. {@code add} recusa o nome que outra conexão do workspace já tem
 * (sem diferenciar maiúsculas) com {@code connection_name_taken}.
 * {@code replace} e {@code remove} gravam só se a revisão gravada ainda for a
 * de {@code read} (senão, {@code precondition_failed}); {@code replace} recusa
 * o nome tomado como {@code add}, e {@code remove} recusa a conexão que alguma
 * versão publicada usa com {@code connection_in_use}, conferido na própria
 * gravação, e a que já saiu com {@code connection_not_found}.
 */
public interface Connections {

  /** As conexões do workspace, por nome. */
  Uni<List<Connection>> list(WorkspaceId workspace);

  Uni<Connection> find(WorkspaceId workspace, ConnectionId id);

  /** NOTE: as três escritas gravam o recibo da chave na mesma transação. */
  Uni<Void> add(Connection connection, CommandContext context);

  Uni<Void> replace(Connection read, Connection changed,
      CommandContext context);

  Uni<Void> remove(Connection read, CommandContext context);
}
