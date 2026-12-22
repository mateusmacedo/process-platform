package dev.processplatform.run.core.domain.port.out;

import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O grafo de uma versão do {@code process}, para validar o mapa do plano. A
 * consulta vai com a credencial de quem pediu: sem permissão de leitura de
 * processos, a falha chega como {@code forbidden}. Vazio quando a versão não
 * existe no workspace.
 */
public interface ProcessGraphs {

  Uni<Optional<Graph>> find(WorkspaceId workspace, ProcessRef version);
}
