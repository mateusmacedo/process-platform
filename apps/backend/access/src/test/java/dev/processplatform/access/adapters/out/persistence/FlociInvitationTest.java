package dev.processplatform.access.adapters.out.persistence;

import static dev.processplatform.access.adapters.out.identity.FlociCognito.assertFails;
import static dev.processplatform.access.adapters.out.identity.FlociCognito.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.access.core.application.service.CommandKey;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.access.adapters.out.identity.FlociCognito;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.application.service.IdentifyPerson;
import dev.processplatform.access.core.application.service.InvitePerson;
import dev.processplatform.access.core.application.service.ResolveGrants;
import dev.processplatform.access.core.application.service.WorkspaceMember;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminInitiateAuthResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AuthFlowType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ChallengeNameType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ExplicitAuthFlowsType;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O convite de ponta a ponta contra o Floci, sem implantar nada: o caso de uso
 * convida uma pessoa nova pelo adaptador real do Cognito, o e-mail com a senha
 * temporária chega à caixa local do SES, a pessoa troca a senha provisória no
 * provedor (o primeiro login), e o {@code IdentifyPerson} do primeiro acesso
 * passa o vínculo de pendente a ativo, o que o {@code ResolveGrants} confirma.
 * A pessoa e as linhas gravadas são apagadas no fim.
 *
 * <p>
 * WHY: o provedor, as pessoas e os vínculos são os de verdade; só os espaços e
 * os papéis ficam em memória, porque não entram no que se prova aqui. A senha
 * temporária só passa pela memória do teste e nunca é impressa.
 */
@Tag("floci")
class FlociInvitationTest {

  private static final String TABLE = "process-platform-local-access";
  private static final URI FLOCI = URI.create("http://localhost:4566");
  private static final String SES_MAILBOX = "http://localhost:4566/_aws/ses";
  private static final String MAIL_SUBJECT = "Your temporary password";
  // NOTE: o modelo do e-mail termina a frase com ponto depois da senha.
  private static final Pattern CREDENTIALS = Pattern.compile(
      "username is (\\S+) and temporary password is (\\S+?)\\.?\\s*$");
  private static final Pattern SUBJECT_CLAIM = Pattern
      .compile("\"sub\"\\s*:\\s*\"([^\"]+)\"");
  private static final Duration MAIL_PATIENCE = Duration.ofSeconds(40);
  private static final Duration MAIL_POLL = Duration.ofMillis(500);
  private static final String NEW_PASSWORD = "Senha-Nova-9876!";
  private static final ObjectMapper JSON = new ObjectMapper();

  private final FlociCognito floci = new FlociCognito();
  private final DynamoDbAsyncClient dynamo = DynamoDbAsyncClient.builder()
      .endpointOverride(FLOCI).region(Region.US_EAST_1)
      .credentialsProvider(StaticCredentialsProvider
          .create(AwsBasicCredentials.create("test", "test")))
      .build();
  private final DynamoDbEnhancedAsyncClient enhanced = DynamoDbEnhancedAsyncClient
      .builder().dynamoDbClient(dynamo).build();
  private final DynamoPeople people = new DynamoPeople(enhanced,
      MockedDynamo.onTable(TABLE));
  private final DynamoMemberships memberships = new DynamoMemberships(enhanced,
      MockedDynamo.onTable(TABLE));
  private final InMemoryRoles roles = new InMemoryRoles();
  private final InMemoryWorkspaces workspaces = new InMemoryWorkspaces(roles);
  private final ResolveGrants resolveGrants = new ResolveGrants(workspaces,
      roles, memberships);
  private final WorkspaceId workspace = new WorkspaceId(
      "w-floci-" + UUID.randomUUID());
  private final RoleId managerRole = new RoleId(
      "r-manager-" + UUID.randomUUID());
  private final RoleId readerRole = new RoleId("r-reader-" + UUID.randomUUID());
  private final PersonId inviterId = new PersonId(
      "p-floci-inviter-" + UUID.randomUUID());
  private final ExternalIdentity inviterLogin = new ExternalIdentity(
      FlociCognito.ISSUER, "sub-floci-" + UUID.randomUUID());
  private final String email = "invite-" + UUID.randomUUID() + "@example.test";
  private PersonId invitedId;
  private ExternalIdentity invited;
  private String testClientId;

  @AfterEach
  void cleanUp() {
    if (testClientId != null) {
      floci.cognito.deleteUserPoolClient(request -> request
          .userPoolId(floci.poolId).clientId(testClientId)).join();
    }
    if (invited != null) {
      floci.cognito.adminDeleteUser(AdminDeleteUserRequest.builder()
          .userPoolId(floci.poolId).username(invited.subject()).build())
          .join();
      remove(AccessTable.identityKey(invited), AccessTable.LINK);
    }
    if (invitedId != null) {
      remove(AccessTable.person(invitedId), AccessTable.PROFILE);
      remove(AccessTable.person(invitedId), AccessTable.IDENTITY);
      remove(AccessTable.workspace(workspace),
          AccessTable.MEMBER_PREFIX + invitedId.value());
    }
    remove(AccessTable.email(email), AccessTable.LINK);
    remove(AccessTable.person(inviterId), AccessTable.PROFILE);
    remove(AccessTable.person(inviterId), AccessTable.IDENTITY);
    remove(AccessTable.identityKey(inviterLogin), AccessTable.LINK);
    remove(AccessTable.workspace(workspace),
        AccessTable.MEMBER_PREFIX + inviterId.value());
  }

  @Test
  void theInvitationReachesTheMailboxAndTheFirstLoginTurnsThePendingMemberActive()
      throws Exception {
    setUpWorkspaceWithAnInviter();
    InvitePerson invitePerson = new InvitePerson(resolveGrants, floci.provider,
        people, memberships, () -> new PersonId("p-floci-" + UUID.randomUUID()),
        Clock.systemUTC(),
        new DynamoReceipts(enhanced, MockedDynamo.onTable(TABLE)));

    WorkspaceMember member = await(
        invitePerson.execute(new InvitePerson.Command(
            new Actor(inviterId, false), workspace, "Convidada Floci", email,
            readerRole), invitationKey()))
        .value();
    invitedId = member.membership().person();
    invited = await(people.identityOf(invitedId));

    assertTrue(member.membership().pending());
    assertTrue(await(people.find(invitedId)).awaitingFirstLogin());
    assertEquals(invitedId, await(people.findByEmail(email.toUpperCase()))
        .id());

    Mail mail = waitForTheInvitationMail();
    System.out.println("invitation mail found after " + mail.waitedMillis()
        + " ms in the SES mailbox of the Floci");
    assertEquals(invited.subject(), mail.username());

    String token = firstLogin(mail);
    assertEquals(invited.subject(), subjectOf(token));

    assertEquals(AccessError.Code.FORBIDDEN,
        assertFails(
            resolveGrants.execute(new Actor(invitedId, false), workspace))
            .code());

    IdentifyPerson identifyPerson = new IdentifyPerson(people, memberships,
        floci.provider, () -> new PersonId("p-unused"));
    Person identified = await(identifyPerson.execute(
        new ExternalIdentity(FlociCognito.ISSUER, subjectOf(token))));

    assertEquals(invitedId, identified.id());
    Membership activated = await(memberships.find(workspace, invitedId));
    assertFalse(activated.pending());
    assertNotNull(activated.invitedAt());
    assertFalse(await(people.find(invitedId)).awaitingFirstLogin());
    Set<Permission> held = await(resolveGrants
        .execute(new Actor(invitedId, false), workspace)).held();
    assertEquals(Set.of(Permission.BOARDS_READ), held);
    assertTrue(await(memberships.in(workspace)).stream()
        .anyMatch(found -> found.person().equals(invitedId)));
  }

  private void setUpWorkspaceWithAnInviter() {
    await(workspaces.create(new Workspace(workspace, "Floci convite"),
        Role.administrator(new RoleId("r-admin-" + UUID.randomUUID()))));
    await(roles.save(workspace, Role.create(managerRole, "Gestor",
        Set.of(Permission.MEMBERS_MANAGE, Permission.BOARDS_READ))));
    await(roles.save(workspace, Role.create(readerRole, "Leitor",
        Set.of(Permission.BOARDS_READ))));
    await(people.register(
        new Person(inviterId,
            new Profile("Quem convida", "inviter@floci.test")),
        inviterLogin));
    await(memberships.save(
        Membership.create(workspace, inviterId, Set.of(managerRole))));
  }

  private Mail waitForTheInvitationMail() throws Exception {
    HttpClient http = HttpClient.newHttpClient();
    HttpRequest request = HttpRequest.newBuilder(URI.create(SES_MAILBOX))
        .timeout(Duration.ofSeconds(5)).GET().build();
    long started = System.nanoTime();
    long deadline = started + MAIL_PATIENCE.toNanos();
    while (System.nanoTime() < deadline) {
      HttpResponse<String> response = http.send(request,
          HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      Optional<Mail> found = mailTo(JSON.readTree(response.body()));
      if (found.isPresent()) {
        long waited = Duration.ofNanos(System.nanoTime() - started).toMillis();
        return found.get().after(waited);
      }
      pauseUntilTheNextPoll();
    }
    throw new AssertionError("the invitation mail did not reach the mailbox in "
        + MAIL_PATIENCE.toSeconds() + " s");
  }

  private static void pauseUntilTheNextPoll() throws InterruptedException {
    LockSupport.parkNanos(MAIL_POLL.toNanos());
    if (Thread.interrupted()) {
      throw new InterruptedException();
    }
  }

  private Optional<Mail> mailTo(JsonNode mailbox) {
    for (JsonNode message : mailbox.path("messages")) {
      boolean sentToTheInvited = false;
      for (JsonNode address : message.path("Destination")
          .path("ToAddresses")) {
        sentToTheInvited |= email.equalsIgnoreCase(address.asText());
      }
      if (sentToTheInvited
          && MAIL_SUBJECT.equals(message.path("Subject").asText())) {
        Matcher credentials = CREDENTIALS
            .matcher(message.path("Body").path("text_part").asText());
        assertTrue(credentials.find(), "the mail has no credentials");
        return Optional.of(new Mail(credentials.group(1),
            credentials.group(2), 0));
      }
    }
    return Optional.empty();
  }

  // WHY: o cliente do painel é do Terraform e pede o segredo dele; o teste cria o
  // próprio, sem segredo, e o apaga no fim.
  private String firstLogin(Mail mail) {
    testClientId = floci.cognito.createUserPoolClient(request -> request
        .userPoolId(floci.poolId)
        .clientName("floci-invitation-" + UUID.randomUUID())
        .generateSecret(false)
        .explicitAuthFlows(ExplicitAuthFlowsType.ALLOW_ADMIN_USER_PASSWORD_AUTH,
            ExplicitAuthFlowsType.ALLOW_REFRESH_TOKEN_AUTH))
        .join().userPoolClient().clientId();
    String clientId = testClientId;
    AdminInitiateAuthResponse challenge = floci.cognito
        .adminInitiateAuth(request -> request.userPoolId(floci.poolId)
            .clientId(clientId).authFlow(AuthFlowType.ADMIN_USER_PASSWORD_AUTH)
            .authParameters(Map.of("USERNAME", mail.username(), "PASSWORD",
                mail.temporaryPassword())))
        .join();
    assertEquals(ChallengeNameType.NEW_PASSWORD_REQUIRED,
        challenge.challengeName());
    return floci.cognito.adminRespondToAuthChallenge(request -> request
        .userPoolId(floci.poolId).clientId(clientId)
        .challengeName(ChallengeNameType.NEW_PASSWORD_REQUIRED)
        .session(challenge.session())
        .challengeResponses(Map.of("USERNAME", mail.username(),
            "NEW_PASSWORD", NEW_PASSWORD)))
        .join().authenticationResult().accessToken();
  }

  private static String subjectOf(String token) {
    String payload = new String(
        Base64.getUrlDecoder().decode(token.split("\\.")[1]),
        StandardCharsets.UTF_8);
    Matcher subject = SUBJECT_CLAIM.matcher(payload);
    assertTrue(subject.find(), "the access token has no sub claim");
    return subject.group(1);
  }

  private void remove(String partition, String sort) {
    dynamo.deleteItem(request -> request.tableName(TABLE).key(Map.of("pk",
        AttributeValue.fromS(partition), "sk", AttributeValue.fromS(sort))))
        .join();
  }

  private record Mail(String username, String temporaryPassword,
      long waitedMillis) {

    Mail after(long waited) {
      return new Mail(username, temporaryPassword, waited);
    }

    @Override
    public String toString() {
      return "Mail[username=" + username + "]";
    }
  }

  private static CommandKey invitationKey() {
    return new CommandKey(new IdempotencyKey(UUID.randomUUID().toString()),
        "floci-invitation");
  }
}
