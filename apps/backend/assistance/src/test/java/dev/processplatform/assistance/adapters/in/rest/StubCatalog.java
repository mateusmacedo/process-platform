package dev.processplatform.assistance.adapters.in.rest;

import java.util.List;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.CatalogActivity;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ActivityCatalog;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/** O catálogo dos testes da rota, com uma atividade que só existe neles. */
@Mock
@ApplicationScoped
public class StubCatalog implements ActivityCatalog {

  static final CatalogActivity RESERVE = new CatalogActivity(
      "sala.reservar.v2", "Reservar sala", "Reserva uma sala", false,
      List.of(new CatalogActivity.Input("assunto", "Assunto", "", "text",
          true, List.of())));

  private AssistanceError failure;

  public void clear() {
    failure = null;
  }

  public void failWith(AssistanceError error) {
    failure = error;
  }

  @Override
  public Uni<List<CatalogActivity>> in(WorkspaceId workspace) {
    return failure == null
        ? Uni.createFrom().item(List.of(RESERVE))
        : Uni.createFrom().failure(failure);
  }
}
