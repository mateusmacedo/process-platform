package dev.processplatform.run.core.domain.port.out;

import java.util.List;

import dev.processplatform.run.core.domain.model.ListedIncident;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Os incidentes da projeção das execuções, para a lista do workspace
 * (ADR 0043).
 *
 * <p>
 * NOTE: {@code listOpen} emite os incidentes abertos do workspace, do aberto
 * há mais tempo para o mais novo, até {@code limit} por página; o cursor da
 * página seguinte é {@code null} na última, e um cursor que ela não emitiu é
 * entrada inválida. A lista é eventual: o incidente aberto agora pode demorar
 * a aparecer, e o resolvido, a sair.
 */
public interface Incidents {

  Uni<Page> listOpen(WorkspaceId workspace, String cursor, int limit);

  record Page(List<ListedIncident> incidents, String nextCursor) {

    public Page {
      incidents = List.copyOf(incidents);
    }
  }
}
