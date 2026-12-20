package dev.playground.run.core.domain.port.out;

import dev.playground.process.graph.domain.model.Graph;
import dev.playground.run.core.domain.model.ProcessRef;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import java.util.Optional;

/**
 * O grafo de uma versão do {@code process}, para validar o mapa do plano. A
 * consulta vai com a credencial de quem pediu: sem permissão de leitura de
 * processos, a falha chega como {@code forbidden}. Vazio quando a versão não
 * existe no workspace.
 */
public interface ProcessGraphs {

  Uni<Optional<Graph>> find(WorkspaceId workspace, ProcessRef version);
}
