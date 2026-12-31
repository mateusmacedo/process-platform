package dev.processplatform.access.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import dev.processplatform.access.adapters.out.persistence.InMemoryMemberships;
import dev.processplatform.access.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.access.adapters.out.persistence.InMemoryRecentWorkspaces;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.response.ValidatableResponse;
import jakarta.inject.Inject;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
@TestSecurity(user = "sub-recent")
@OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
    @Claim(key = "sub", value = "sub-recent")})
class RecentWorkspacesResourceTest {

  private static final String SAVED = "Recent workspace saved workspaceId=";

  @Inject
  AccessSeeds seeds;

  @Inject
  InMemoryRecentWorkspaces recents;

  @Inject
  InMemoryReceipts receipts;

  @Inject
  InMemoryMemberships memberships;

  @BeforeEach
  void knowTheSignedInPersonAtTheProvider() {
    seeds.atTheProvider("sub-recent", "Rita", "");
  }

  @AfterEach
  void forgetTheChoices() {
    recents.reset();
    receipts.reset();
  }

  @Test
  void listsNothingBeforeTheFirstChoice() {
    me().statusCode(200).body("recentWorkspaceIds", empty());
  }

  @Test
  void listsTheChosenWorkspacesNewestFirstWithoutRepeating() {
    String first = joined();
    String second = joined();

    open(first).statusCode(204);
    open(second).statusCode(204);
    open(first).statusCode(204);

    me().body("recentWorkspaceIds", contains(first, second));
  }

  @Test
  void keepsTheFiveNewest() {
    List<String> chosen = IntStream.range(0, 6).mapToObj(number -> joined())
        .toList();

    chosen.forEach(workspace -> open(workspace).statusCode(204));

    me().body("recentWorkspaceIds", contains(chosen.get(5), chosen.get(4),
        chosen.get(3), chosen.get(2), chosen.get(1)));
  }

  @Test
  void leavesOutTheDeletedWorkspace() {
    String kept = joined();
    String deleted = joined(Permission.WORKSPACE_MANAGE);
    open(deleted).statusCode(204);
    open(kept).statusCode(204);

    given()
        .header(IfMatch.HEADER,
            IfMatch.toEtag(seeds.workspaceRevision(new WorkspaceId(deleted))))
        .when().delete("/workspaces/" + deleted).then().statusCode(204);

    me().body("recentWorkspaceIds", contains(kept));
  }

  @Test
  void leavesOutTheWorkspaceThatThePersonWasRemovedFrom() {
    String kept = joined();
    String left = joined();
    open(left).statusCode(204);
    open(kept).statusCode(204);

    remove(left);

    me().body("recentWorkspaceIds", contains(kept));
  }

  @Test
  void answersTheSameNotFoundForTheUnknownAndTheUnreachableWorkspace() {
    String unreachable = seeds
        .workspace(AccessSeeds.uniqueName("Alheio")).value();

    String message = open("w-unknown-" + UUID.randomUUID()).statusCode(404)
        .body("error.code", is("not_found")).extract().path("error.message");

    open(unreachable).statusCode(404).body("error.code", is("not_found"))
        .body("error.message", is(message));
    me().body("recentWorkspaceIds", empty());
  }

  @Test
  void answersNotFoundWhileTheInvitationIsPending() {
    WorkspaceId workspace = seeds
        .workspace(AccessSeeds.uniqueName("Convite"));
    RoleId role = seeds.role(workspace, Permission.BOARDS_READ);
    memberships.save(Membership.invite(workspace, myId(), Set.of(role),
        Instant.parse("2026-12-30T10:00:00Z"))).await().indefinitely();

    open(workspace.value()).statusCode(404)
        .body("error.code", is("not_found"));
  }

  @Test
  @TestSecurity(user = "sub-recent-root", roles = "platform-admins")
  @OidcSecurity(claims = {@Claim(key = "iss", value = AccessSeeds.ISSUER),
      @Claim(key = "sub", value = "sub-recent-root")})
  void letsThePlatformAdministratorChooseAnyWorkspace() {
    seeds.atTheProvider("sub-recent-root", "Raiz", "");
    String workspace = seeds
        .workspace(AccessSeeds.uniqueName("Plataforma")).value();

    open(workspace).statusCode(204);

    me().body("recentWorkspaceIds", contains(workspace));
  }

  @Test
  void refusesTheRequestWithoutTheKey() {
    String workspace = joined();

    given().noFiltersOfType(IdempotencyKeys.Header.class).when()
        .put(path(workspace)).then().statusCode(400)
        .body("error.code", is("invalid_input"));
  }

  @Test
  void doesNotReorderAgainWhenAnOlderRequestIsRepeated() {
    String first = joined();
    String second = joined();
    String key = newKey();
    open(first, key).statusCode(204);
    open(second).statusCode(204);

    open(first, key).statusCode(204);

    me().body("recentWorkspaceIds", contains(second, first));
  }

  @Test
  void refusesTheSameKeyForAnotherWorkspace() {
    String key = newKey();
    open(joined(), key).statusCode(204);

    open(joined(), key).statusCode(409)
        .body("error.code", is("idempotency_key_reused"));
  }

  @Test
  void logsAndMeasuresTheChoiceOnceWithoutThePerson() {
    String workspace = joined();
    String person = myId().value();
    String key = newKey();

    try (CapturedLog log = CapturedLog.ofTheService();
        MeasureLines measures = MeasureLines.capture()) {
      open(workspace, key).statusCode(204);
      open(workspace, key).statusCode(204);

      List<String> saved = log.lines().stream()
          .filter(line -> line.getFormattedMessage().startsWith(SAVED))
          .peek(line -> assertEquals("INFO", line.getLevel().getName()))
          .map(ExtLogRecord::getFormattedMessage).toList();
      assertEquals(List.of(SAVED + workspace), saved);
      List<String> switches = measures.of("WorkspaceSwitches");
      assertEquals(1, switches.size());
      assertFalse(switches.getFirst().contains(person), switches.getFirst());
      assertEquals(1, measures.of("ReplayedRequests").size());
    }
  }

  @Test
  void countsTheRefusedChoiceWithoutThePerson() {
    String unreachable = seeds
        .workspace(AccessSeeds.uniqueName("Alheio")).value();
    String person = myId().value();

    try (MeasureLines measures = MeasureLines.capture()) {
      open(unreachable).statusCode(404);

      List<String> refusals = measures.of("RequestRefusals");
      assertEquals(1, refusals.size());
      assertTrue(refusals.getFirst().contains("\"code\":\"not_found\""),
          refusals.getFirst());
      assertFalse(refusals.getFirst().contains(person), refusals.getFirst());
      assertEquals(0, measures.of("WorkspaceSwitches").size());
    }
  }

  private String joined() {
    return joined(Permission.BOARDS_READ);
  }

  private String joined(Permission granted) {
    WorkspaceId workspace = seeds
        .workspace(AccessSeeds.uniqueName("Recente"));
    seeds.member(workspace, myId(), granted);
    return workspace.value();
  }

  private void remove(String workspace) {
    Membership mine = memberships.find(new WorkspaceId(workspace), myId())
        .await().indefinitely();
    memberships.remove(mine, List.of()).await().indefinitely();
  }

  private static PersonId myId() {
    return new PersonId(me().statusCode(200).extract().path("id"));
  }

  private static ValidatableResponse me() {
    return given().when().get("/me").then();
  }

  private static ValidatableResponse open(String workspace) {
    return open(workspace, newKey());
  }

  private static ValidatableResponse open(String workspace, String key) {
    return given().header(IdempotencyKeys.HEADER, key).when()
        .put(path(workspace)).then();
  }

  private static String path(String workspace) {
    return "/me/recent-workspaces/" + workspace;
  }

  private static String newKey() {
    return "key-" + UUID.randomUUID();
  }
}
