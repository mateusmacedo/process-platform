package dev.processplatform.integration.core.application.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import dev.processplatform.integration.core.domain.model.InboundReception;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.ReceptionPage;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.integration.core.domain.port.out.InboundReceptions;
import io.smallrye.mutiny.Uni;

/**
 * As recepções em memória, de uma integração só. A página é por posição: o
 * cursor
 * é o índice do primeiro item da página seguinte.
 */
public final class InMemoryInboundReceptions implements InboundReceptions {

  private final List<InboundReception> stored = new ArrayList<>();

  @Override
  public Uni<Void> save(WorkspaceId workspace, IntegrationId integration,
      InboundReception reception) {
    stored.add(reception);
    return Uni.createFrom().voidItem();
  }

  @Override
  public Uni<ReceptionPage> latest(WorkspaceId workspace,
      IntegrationId integration, int limit, String cursor) {
    List<InboundReception> newestFirst = new ArrayList<>(stored);
    Collections.reverse(newestFirst);
    int start = cursor == null ? 0 : Integer.parseInt(cursor);
    int end = Math.min(start + limit, newestFirst.size());
    String next = end < newestFirst.size() ? Integer.toString(end) : null;
    return Uni.createFrom().item(
        new ReceptionPage(newestFirst.subList(start, end), next));
  }
}
