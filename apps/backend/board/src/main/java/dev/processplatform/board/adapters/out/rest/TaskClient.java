package dev.processplatform.board.adapters.out.rest;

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
 * A consulta do board ao {@code task}: a tarefa que a pessoa quer delegar a um
 * cartão filho, ou que o filho executa quando vai para a conclusão. Só os
 * campos que o board usa; o resto da resposta é ignorado.
 */
@RegisterRestClient(configKey = "task")
@RegisterClientHeaders
public interface TaskClient {

  @GET
  @Path("/v1/workspaces/{workspaceId}/tasks/{taskId}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Task> task(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("taskId") String taskId);

  /**
   * A tarefa: a execução, o cartão dono, o nome da etapa, o estado, como a
   * etapa se resolve e os campos dela.
   */
  record Task(String runId, String cardId, String stepName, String state,
      String resolution, List<Field> fields) {
  }

  /**
   * Um campo da etapa, só com o que diz se ele é cobrado: se é obrigatório e a
   * regra que o mostra, com o que ela lê dos outros campos.
   */
  record Field(String id, String type, boolean required, String key,
      String visibleWhen) {
  }
}
