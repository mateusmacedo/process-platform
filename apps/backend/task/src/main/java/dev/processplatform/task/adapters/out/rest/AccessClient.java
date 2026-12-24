package dev.processplatform.task.adapters.out.rest;

import java.util.List;

import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * As consultas do task ao {@code access}: o {@code GET /me}, com a pessoa que
 * chama e as permissões dela por workspace, e o membro do workspace, com os
 * papéis e os agrupamentos dele, que responde {@code 404} quando a pessoa não
 * participa. Só os campos que o task usa; o resto da resposta é ignorado.
 */
@RegisterRestClient(configKey = "access")
@RegisterClientHeaders
public interface AccessClient {

  @GET
  @Path("/me")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Me> me(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization);

  @GET
  @Path("/workspaces/{workspaceId}/members/{personId}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Member> member(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("personId") String personId);

  record Me(String id, List<JoinedWorkspace> workspaces) {
  }

  /**
   * NOTE: {@code roles} são os IDs dos papéis da pessoa no workspace, e
   * {@code groups}, os agrupamentos do diretório de que ela faz parte.
   */
  record Member(String personId, List<String> roles,
      List<MemberGroup> groups) {
  }

  /**
   * Um agrupamento da pessoa: o tipo ({@code group}, {@code position} ou
   * {@code unit}) e o ID.
   */
  record MemberGroup(String kind, String id) {
  }

  record JoinedWorkspace(String id, List<String> permissions) {
  }
}
