package dev.processplatform.process.adapters.out.persistence;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.adapters.in.rest.Documents;
import dev.processplatform.process.adapters.out.rest.AccessClient;
import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.core.domain.port.out.Partners;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;
import jakarta.inject.Inject;

/**
 * O uso do parceiro gravado de verdade na tabela do Floci: a publicação marca o
 * parceiro, a leitura diz o processo, e a remoção pedida por quem leu o parceiro
 * ainda livre é recusada como uso, pelo item que a transação devolve
 * (ADR 0059). Roda pela task {@code flociTest}, com o Floci no ar.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class FlociPartnerUsageTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-floci");
  private static final String WS = "/v1/workspaces/w-floci";
  private static final Duration PATIENCE = Duration.ofSeconds(10);
  private static final ObjectMapper JSON = new ObjectMapper();

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  Partners partners;

  @BeforeEach
  void grantEverything() {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana", List.of(
            new AccessClient.JoinedWorkspace("w-floci", List.of(
                "processes:read", "processes:create", "processes:update",
                "processes:publish", "workspace:manage"))))));
  }

  private static String uniqueName() {
    return "Floci " + UUID.randomUUID();
  }

  private static String createPartner(String type) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("type", type, "name", uniqueName()))
        .post(WS + "/partners").then().statusCode(201).extract()
        .path("partnerId");
  }

  private static String publishCiting(String name, String company,
      String role) throws Exception {
    Map<String, Object> body = new HashMap<>();
    body.put("name", name);
    body.put("document",
        JSON.readTree(Documents.collaborating(company, role, "task-1")));
    String id = given().contentType(ContentType.JSON).body(body)
        .post(WS + "/processes").then().statusCode(201).extract().path("id");
    String revision = given().get(WS + "/processes/" + id + "/draft").then()
        .statusCode(200).extract().path("revision.id");
    given().header("Idempotency-Key", "k-" + UUID.randomUUID())
        .header("If-Match", "\"" + revision + "\"")
        .post(WS + "/processes/" + id + "/versions").then().statusCode(201);
    return id;
  }

  @Test
  void refusesThePartnerThatCameIntoUseAfterItWasRead() throws Exception {
    String company = createPartner("entity");
    Partner readWhileFree = partners
        .find(WORKSPACE, new PartnerId(company)).await().atMost(PATIENCE);
    String name = uniqueName();
    String process = publishCiting(name, company, createPartner("role"));
    UniAwait<Void> removing = partners.remove(readWhileFree,
        new CommandContext(new PersonId("ana"),
            new IdempotencyKey("remove-acme"),
            "hash", "path"))
        .await();

    ProcessError refused = assertThrows(ProcessError.class,
        () -> removing.atMost(PATIENCE));

    assertEquals(ProcessError.Code.PARTNER_IN_USE, refused.code());
    given().get(WS + "/partners/" + company).then().statusCode(200)
        .body("usedBy.processId", equalTo(List.of(process)))
        .body("usedBy.versions", equalTo(List.of(List.of(1))));
    given().header("If-Match", "\"1\"").delete(WS + "/partners/" + company)
        .then().statusCode(409)
        .body("error.code", equalTo("partner_in_use"))
        .body("error.message", containsString(name));
  }

  @Test
  void removesThePartnerNoVersionCites() {
    String company = createPartner("entity");

    given().header("If-Match", "\"1\"").delete(WS + "/partners/" + company)
        .then().statusCode(204);

    given().get(WS + "/partners/" + company).then().statusCode(404);
  }
}
