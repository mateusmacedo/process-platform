package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.ResponseStatus;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.access.core.application.service.CreatePerson;
import dev.processplatform.access.core.application.service.DeactivatePerson;
import dev.processplatform.access.core.application.service.ReactivatePerson;
import dev.processplatform.access.core.application.service.SearchPeople;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: quem pode buscar, criar, desativar e reativar pessoas é decidido pelo
 * núcleo.
 */
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/people")
@Authenticated
public class PeopleResource {

  private static final int CREATED = 201;
  private static final String DEACTIVATION = "deactivate_person";

  private final Caller caller;
  private final SearchPeople searchPeople;
  private final CreatePerson createPerson;
  private final DeactivatePerson deactivatePerson;
  private final ReactivatePerson reactivatePerson;
  private final KeyedRequests keyed;

  PeopleResource(Caller caller, SearchPeople searchPeople,
      CreatePerson createPerson, DeactivatePerson deactivatePerson,
      ReactivatePerson reactivatePerson,
      KeyedRequests keyed) {
    this.caller = caller;
    this.searchPeople = searchPeople;
    this.createPerson = createPerson;
    this.deactivatePerson = deactivatePerson;
    this.reactivatePerson = reactivatePerson;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200", description = "Página de pessoas",
      content = @Content(
          schema = @Schema(implementation = PeopleResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Produces(MediaType.APPLICATION_JSON)
  public Uni<PeopleResponse> search(@RestQuery String query,
      @RestQuery String cursor) {
    return caller.actor()
        .flatMap(actor -> searchPeople
            .execute(new SearchPeople.Command(actor, query, cursor)))
        .map(PeopleResponse::of);
  }

  @APIResponse(responseCode = "201", description = "Pessoa criada",
      content = @Content(schema = @Schema(
          implementation = PeopleResponse.PersonResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A pessoa já existe no provedor de identidade",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "O provedor de identidade não respondeu",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @ResponseStatus(CREATED)
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Uni<PeopleResponse.PersonResponse> create(
      @NotNull @Valid PersonRequest request,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    return keyed
        .run("create_person", key,
            command -> caller.actor().flatMap(actor -> createPerson
                .execute(actor, request.name(), request.email(), command)))
        .map(answer -> PeopleResponse.PersonResponse.of(answer.value()));
  }

  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "204", description = "Pessoa desativada")
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Pessoa não encontrada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A pessoa já estava desativada, ou é a última que "
          + "administra a plataforma",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "O provedor de identidade não respondeu",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{personId}/deactivation")
  public Uni<Void> deactivate(@RestPath @NotBlank String personId,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    Runnable skipped = keyed.skippedSteps(DEACTIVATION,
        "actor_not_platform_admin");
    return keyed
        .run(DEACTIVATION, key,
            command -> caller.actor().flatMap(actor -> deactivatePerson
                .execute(actor, new PersonId(personId), command)
                .invoke(answer -> {
                  if (answer.replayed() && !actor.platformAdmin()) {
                    skipped.run();
                  }
                })))
        .replaceWithVoid();
  }

  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "204", description = "Pessoa reativada")
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Pessoa não encontrada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = "A pessoa já estava ativa",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "O provedor de identidade não respondeu",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{personId}/reactivation")
  public Uni<Void> reactivate(@RestPath @NotBlank String personId,
      @RestHeader(KeyedRequests.HEADER) @Parameter(
          required = true) String key) {
    return keyed
        .run("reactivate_person", key,
            command -> caller.actor().flatMap(actor -> reactivatePerson
                .execute(actor, new PersonId(personId), command)))
        .replaceWithVoid();
  }
}
