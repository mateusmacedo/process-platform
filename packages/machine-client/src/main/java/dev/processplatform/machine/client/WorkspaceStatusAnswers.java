package dev.processplatform.machine.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

/**
 * A leitura da resposta da consulta de situação: 204 é ativo, o 404 com
 * {@code code=not_found} é excluído e o resto é falha, que segue como veio.
 *
 * <p>
 * WHY: o 404 sem esse corpo vem de um endereço errado ou de um intermediário, e
 * não diz nada sobre o workspace.
 */
public final class WorkspaceStatusAnswers {

  private static final ObjectMapper JSON = new ObjectMapper();

  private WorkspaceStatusAnswers() {
  }

  public static Uni<Boolean> isDeleted(Uni<Void> status) {
    return status.map(active -> false)
        .onFailure(WorkspaceStatusAnswers::isDeletion)
        .recoverWithItem(true);
  }

  private static boolean isDeletion(Throwable failure) {
    if (!(failure instanceof WebApplicationException refused)) {
      return false;
    }
    Response response = refused.getResponse();
    if (response.getStatus() != Response.Status.NOT_FOUND.getStatusCode()
        || !response.hasEntity()) {
      return false;
    }
    try {
      String code = JSON.readTree(response.readEntity(String.class))
          .path("error").path("code").asText("");
      return "not_found".equals(code);
    } catch (JsonProcessingException | IllegalStateException unreadable) {
      return false;
    }
  }
}
