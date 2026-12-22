package dev.processplatform.run.adapters.out.persistence;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.ListedIncident;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Incidents;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Singleton;

/**
 * O fake da lista de incidentes como bean dos testes do Quarkus: os
 * incidentes abertos das execuções guardadas no fake das execuções, do
 * aberto há mais tempo para o mais novo, numa página só.
 *
 * <p>
 * WHY: {@code Singleton}, como o fake das execuções, que ele recebe no
 * construtor.
 */
@Mock
@Singleton
public class InMemoryIncidents implements Incidents {

  private final InMemoryRuns runs;

  InMemoryIncidents(InMemoryRuns runs) {
    this.runs = runs;
  }

  @Override
  public Uni<Page> listOpen(WorkspaceId workspace, String cursor, int limit) {
    List<ListedIncident> open = new ArrayList<>();
    for (ProcessRun run : runs.all(workspace)) {
      for (Incident incident : run.incidents()) {
        if (incident.isOpen()) {
          open.add(new ListedIncident(run.id(), run.card(), run.board(),
              run.process(), run.processName(), incident));
        }
      }
    }
    open.sort(Comparator.comparing(listed -> listed.incident().openedAt()));
    return Uni.createFrom().item(new Page(open, null));
  }
}
