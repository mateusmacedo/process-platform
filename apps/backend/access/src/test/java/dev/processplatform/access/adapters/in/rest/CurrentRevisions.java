package dev.processplatform.access.adapters.in.rest;

import java.net.URI;
import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;

import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

/**
 * NOTE: acrescentado por teste, depois do {@code IdempotencyKeys}; põe no
 * pedido que altera ou remove, e que não trouxe {@code If-Match}, a revisão
 * atual do registro, como um cliente que acabou de ler. Quem prova a revisão
 * velha ou ausente é o {@code ConcurrentEditTest}, sem este filtro.
 */
final class CurrentRevisions implements Filter {

  private static final Set<String> CHANGES = Set.of("PUT", "PATCH", "DELETE");

  private final AccessSeeds seeds;

  CurrentRevisions(AccessSeeds seeds) {
    this.seeds = seeds;
  }

  @Override
  public Response filter(FilterableRequestSpecification request,
      FilterableResponseSpecification response, FilterContext context) {
    if (CHANGES.contains(request.getMethod())
        && !request.getHeaders().hasHeaderWithName(IfMatch.HEADER)) {
      String path = URI.create(request.getURI()).getPath();
      request.header(IfMatch.HEADER,
          IfMatch.toEtag(
              orAbsent(() -> revisionAt(List.of(path.split("/"))))));
    }
    return context.next(request, response);
  }

  private long revisionAt(List<String> segments) {
    if (segments.size() < 3 || !"workspaces".equals(segments.get(1))) {
      return 0;
    }
    WorkspaceId workspace = new WorkspaceId(segments.get(2));
    if (segments.size() == 3) {
      return seeds.workspaceRevision(workspace);
    }
    if (segments.size() == 4 && "agent-operators".equals(segments.get(3))) {
      return seeds.agentOperatorsRevision(workspace);
    }
    if (segments.size() < 5) {
      return 0;
    }
    String recordId = segments.get(4);
    return switch (segments.get(3)) {
      case "roles" -> seeds.roleRevision(workspace, recordId);
      case "groups" -> seeds.groupRevision(workspace, recordId);
      case "agents" -> seeds.agentRevision(workspace, recordId);
      case "members" -> seeds.memberRevision(workspace,
          new PersonId(recordId));
      default -> 0;
    };
  }

  // WHY: registro que não existe ou caminho inválido leva a revisão zero, para o
  // pedido chegar à recusa que o teste espera.
  private static long orAbsent(LongSupplier revision) {
    try {
      return revision.getAsLong();
    } catch (RuntimeException missing) {
      return 0;
    }
  }
}
