package dev.processplatform.access.adapters.out.identity;

import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminGetUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminGetUserResponse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Collectors;

import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.adapters.in.rest.CapturedLog;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration.ProviderAccount;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import io.smallrye.mutiny.Uni;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminAddUserToGroupRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminAddUserToGroupResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminCreateUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminCreateUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDisableUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDisableUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminEnableUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminEnableUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminRemoveUserFromGroupRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminRemoveUserFromGroupResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminUserGlobalSignOutRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminUserGlobalSignOutResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeliveryMediumType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.InvalidParameterException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersInGroupRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersInGroupResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UsernameExistsException;

class CognitoIdentityAdministrationTest {

  private static final String POOL = "pool-1";
  private static final String ISSUER = "https://issuer.test/pool";
  private static final String GROUP = "platform-admins";
  private static final ExternalIdentity ANA = new ExternalIdentity(ISSUER,
      "sub-ana");

  private final CognitoIdentityProviderAsyncClient client = mock(
      CognitoIdentityProviderAsyncClient.class);
  private final CognitoIdentityAdministration provider = new CognitoIdentityAdministration(
      client, new Pool(), group());

  private static AccessConfig group() {
    AccessConfig config = mock(AccessConfig.class);
    when(config.platformAdminGroup()).thenReturn(GROUP);
    return config;
  }

  private static <T> T await(Uni<T> pending) {
    return pending.await().atMost(Duration.ofSeconds(5));
  }

  private static AccessError.Code failureOf(Uni<?> pending) {
    return assertThrows(AccessError.class, () -> await(pending)).code();
  }

  private static AttributeType attribute(String name, String value) {
    return AttributeType.builder().name(name).value(value).build();
  }

  private static UserType user(String subject) {
    return UserType.builder().username(subject)
        .attributes(attribute("sub", subject)).build();
  }

  private AdminCreateUserRequest creation() {
    ArgumentCaptor<AdminCreateUserRequest> sent = ArgumentCaptor
        .forClass(AdminCreateUserRequest.class);
    verify(client).adminCreateUser(sent.capture());
    return sent.getValue();
  }

  private void createsUserWith(String subject) {
    when(client.adminCreateUser(any(AdminCreateUserRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(AdminCreateUserResponse
            .builder().user(user(subject)).build()));
  }

  private void answersTheProfile(AttributeType... attributes) {
    when(client.adminGetUser(any(AdminGetUserRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            AdminGetUserResponse.builder().userAttributes(attributes).build()));
  }

  private static List<ExtLogRecord> logged(Runnable action) {
    try (CapturedLog log = CapturedLog
        .of(CognitoIdentityAdministration.class)) {
      action.run();
      return log.lines();
    }
  }

  private void failEveryCall(Throwable failure) {
    when(client.adminGetUser(any(AdminGetUserRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
    when(client.adminCreateUser(any(AdminCreateUserRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
    when(client.adminDisableUser(any(AdminDisableUserRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
    when(client.adminEnableUser(any(AdminEnableUserRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
    when(client
        .adminUserGlobalSignOut(any(AdminUserGlobalSignOutRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
    when(client.adminAddUserToGroup(any(AdminAddUserToGroupRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
    when(client
        .adminRemoveUserFromGroup(any(AdminRemoveUserFromGroupRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
    when(client.listUsersInGroup(any(ListUsersInGroupRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(failure));
  }

  private Map<String, Uni<?>> everyCall() {
    return Map.of("profileOf", provider.profileOf(ANA), "create",
        provider.create(new Profile("Ana", "ana@example.test")), "deactivate",
        provider.deactivate(ANA), "reactivate", provider.reactivate(ANA),
        "endSessions", provider.endSessions(ANA), "addToPlatformGroup",
        provider.addToPlatformGroup(ANA), "removeFromPlatformGroup",
        provider.removeFromPlatformGroup(ANA));
  }

  private void assertEveryCallFailsWith(AccessError.Code code) {
    Map<String, AccessError.Code> codes = everyCall().entrySet().stream()
        .collect(Collectors.toMap(Map.Entry::getKey,
            call -> failureOf(call.getValue())));
    codes.put("platformMembers", failureOf(provider.platformMembers()));
    codes.values().forEach(actual -> assertEquals(code, actual));
    assertEquals(8, codes.size());
  }

  @Test
  void findsTheAccountOfAnEmail() {
    answersTheProfile(attribute("sub", "sub-ana"),
        attribute("email_verified", "true"));

    ProviderAccount found = await(provider.findByEmail("ana@example.com"));

    assertEquals(new ProviderAccount(ANA, true), found);
    ArgumentCaptor<AdminGetUserRequest> sent = ArgumentCaptor
        .forClass(AdminGetUserRequest.class);
    verify(client).adminGetUser(sent.capture());
    assertEquals(POOL, sent.getValue().userPoolId());
    assertEquals("ana@example.com", sent.getValue().username());
  }

  @Test
  void saysThatTheEmailOfTheAccountIsNotConfirmed() {
    answersTheProfile(attribute("sub", "sub-ana"),
        attribute("email_verified", "false"));

    assertFalse(
        await(provider.findByEmail("ana@example.com")).emailVerified());
  }

  @Test
  void treatsTheAccountWithoutTheConfirmationAsNotConfirmed() {
    answersTheProfile(attribute("sub", "sub-ana"));

    assertFalse(
        await(provider.findByEmail("ana@example.com")).emailVerified());
  }

  @Test
  void findsNoAccountForAnUnknownEmail() {
    failEveryCall(
        UserNotFoundException.builder().message("unknown").build());

    assertNull(await(provider.findByEmail("ana@example.com")));
  }

  @Test
  void doesNotTakeAnUnavailableProviderForAnUnknownEmail() {
    failEveryCall(new IllegalStateException("down"));

    assertEquals(AccessError.Code.IDENTITY_UNAVAILABLE,
        failureOf(provider.findByEmail("ana@example.com")));
  }

  @Test
  void readsTheNameAndTheEmailOfThePersonBySub() {
    answersTheProfile(attribute("sub", ANA.subject()),
        attribute("name", "Ana Souza"), attribute("email", "ana@example.test"),
        attribute("email_verified", "true"));

    Profile profile = await(provider.profileOf(ANA));

    assertEquals(new Profile("Ana Souza", "ana@example.test"), profile);
    ArgumentCaptor<AdminGetUserRequest> sent = ArgumentCaptor
        .forClass(AdminGetUserRequest.class);
    verify(client).adminGetUser(sent.capture());
    assertEquals(POOL, sent.getValue().userPoolId());
    assertEquals(ANA.subject(), sent.getValue().username());
  }

  @Test
  void ignoresAnEmailThePersonHasNotConfirmed() {
    answersTheProfile(attribute("name", "Ana Souza"),
        attribute("email", "someone.else@example.test"),
        attribute("email_verified", "false"));

    List<ExtLogRecord> lines = logged(
        () -> assertEquals(new Profile("Ana Souza", ""),
            await(provider.profileOf(ANA))));

    assertEquals(1, lines.size());
    assertTrue(lines.get(0).getFormattedMessage()
        .contains("operation=profileOf subject=" + ANA.subject()));
    assertFalse(lines.get(0).getFormattedMessage()
        .contains("someone.else@example.test"));
  }

  @Test
  void ignoresAnEmailWithoutTheConfirmationMark() {
    answersTheProfile(attribute("email", "ana@example.test"));

    assertEquals(new Profile("", ""), await(provider.profileOf(ANA)));
  }

  @Test
  void readsAnEmptyProfileWhenTheProviderHasNeitherNameNorEmail() {
    answersTheProfile(attribute("sub", ANA.subject()));

    assertEquals(new Profile("", ""), await(provider.profileOf(ANA)));
  }

  @Test
  void logsOnceThatTheProviderDoesNotKnowASignedInIdentity() {
    failEveryCall(UserNotFoundException.builder().message("ana@example.test")
        .build());

    List<ExtLogRecord> lines = logged(() -> assertEquals(
        AccessError.Code.IDENTITY_NOT_FOUND,
        failureOf(provider.profileOf(ANA))));

    assertEquals(1, lines.size());
    assertTrue(lines.get(0).getFormattedMessage()
        .contains("operation=profileOf subject=" + ANA.subject()));
    assertFalse(
        lines.get(0).getFormattedMessage().contains("ana@example.test"));
    assertNull(lines.get(0).getThrown());
  }

  @Test
  void logsOnceThatTheProfileCouldNotBeRead() {
    failEveryCall(new IllegalStateException("boom"));

    List<ExtLogRecord> lines = logged(() -> assertEquals(
        AccessError.Code.IDENTITY_UNAVAILABLE,
        failureOf(provider.profileOf(ANA))));

    assertEquals(1, lines.size());
  }

  @Test
  void createsThePersonWithTheConfirmedEmailAndTheInvitationByEmail() {
    createsUserWith("sub-new");

    ExternalIdentity created = await(
        provider.create(new Profile("Ana Souza", "ana@example.test")));

    assertEquals(new ExternalIdentity(ISSUER, "sub-new"), created);
    AdminCreateUserRequest sent = creation();
    assertEquals(POOL, sent.userPoolId());
    assertEquals("ana@example.test", sent.username());
    assertEquals(List.of(DeliveryMediumType.EMAIL),
        sent.desiredDeliveryMediums());
    assertEquals(
        Map.of("email", "ana@example.test", "email_verified", "true", "name",
            "Ana Souza"),
        sent.userAttributes().stream().collect(
            Collectors.toMap(AttributeType::name, AttributeType::value)));
  }

  @Test
  void leavesTheNameOutWhenThePersonHasNone() {
    createsUserWith("sub-new");

    await(provider.create(new Profile("", "ana@example.test")));

    assertFalse(creation().userAttributes().stream()
        .anyMatch(attribute -> "name".equals(attribute.name())));
  }

  @Test
  void refusesToCreateAPersonWithoutEmailBeforeCallingTheProvider() {
    assertEquals(AccessError.Code.INVALID_INPUT,
        failureOf(provider.create(new Profile("Ana", ""))));

    verify(client, never())
        .adminCreateUser(any(AdminCreateUserRequest.class));
  }

  @Test
  void failsWhenTheProviderAnswersAUserWithoutSub() {
    when(client.adminCreateUser(any(AdminCreateUserRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(AdminCreateUserResponse.builder()
                .user(UserType.builder().username("ana@example.test").build())
                .build()));

    assertEquals(AccessError.Code.IDENTITY_UNAVAILABLE,
        failureOf(provider.create(new Profile("Ana", "ana@example.test"))));
  }

  @Test
  void reportsAPersonThatAlreadyExistsInTheProvider() {
    when(client.adminCreateUser(any(AdminCreateUserRequest.class)))
        .thenReturn(CompletableFuture.failedFuture(
            UsernameExistsException.builder().message("sdk detail").build()));

    Uni<?> pending = provider.create(new Profile("Ana", "ana@example.test"));
    AccessError error = assertThrows(AccessError.class, () -> await(pending));

    assertEquals(AccessError.Code.IDENTITY_EXISTS, error.code());
    assertFalse(error.getMessage().contains("sdk detail"));
  }

  @Test
  void deactivatesThePersonBySub() {
    when(client.adminDisableUser(any(AdminDisableUserRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(AdminDisableUserResponse.builder().build()));

    await(provider.deactivate(ANA));

    ArgumentCaptor<AdminDisableUserRequest> sent = ArgumentCaptor
        .forClass(AdminDisableUserRequest.class);
    verify(client).adminDisableUser(sent.capture());
    assertEquals(POOL, sent.getValue().userPoolId());
    assertEquals("sub-ana", sent.getValue().username());
  }

  @Test
  void reactivatesThePersonBySub() {
    when(client.adminEnableUser(any(AdminEnableUserRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(AdminEnableUserResponse.builder().build()));

    await(provider.reactivate(ANA));

    ArgumentCaptor<AdminEnableUserRequest> sent = ArgumentCaptor
        .forClass(AdminEnableUserRequest.class);
    verify(client).adminEnableUser(sent.capture());
    assertEquals("sub-ana", sent.getValue().username());
  }

  @Test
  void endsEverySessionOfThePerson() {
    when(client
        .adminUserGlobalSignOut(any(AdminUserGlobalSignOutRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            AdminUserGlobalSignOutResponse.builder().build()));

    await(provider.endSessions(ANA));

    ArgumentCaptor<AdminUserGlobalSignOutRequest> sent = ArgumentCaptor
        .forClass(AdminUserGlobalSignOutRequest.class);
    verify(client).adminUserGlobalSignOut(sent.capture());
    assertEquals(POOL, sent.getValue().userPoolId());
    assertEquals("sub-ana", sent.getValue().username());
  }

  @Test
  void putsThePersonInTheConfiguredPlatformGroup() {
    when(client.adminAddUserToGroup(any(AdminAddUserToGroupRequest.class)))
        .thenReturn(CompletableFuture
            .completedFuture(AdminAddUserToGroupResponse.builder().build()));

    await(provider.addToPlatformGroup(ANA));

    ArgumentCaptor<AdminAddUserToGroupRequest> sent = ArgumentCaptor
        .forClass(AdminAddUserToGroupRequest.class);
    verify(client).adminAddUserToGroup(sent.capture());
    assertEquals(GROUP, sent.getValue().groupName());
    assertEquals("sub-ana", sent.getValue().username());
  }

  @Test
  void takesThePersonOutOfTheConfiguredPlatformGroup() {
    when(client
        .adminRemoveUserFromGroup(any(AdminRemoveUserFromGroupRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            AdminRemoveUserFromGroupResponse.builder().build()));

    await(provider.removeFromPlatformGroup(ANA));

    ArgumentCaptor<AdminRemoveUserFromGroupRequest> sent = ArgumentCaptor
        .forClass(AdminRemoveUserFromGroupRequest.class);
    verify(client).adminRemoveUserFromGroup(sent.capture());
    assertEquals(GROUP, sent.getValue().groupName());
    assertEquals("sub-ana", sent.getValue().username());
  }

  @Test
  void listsEveryPageOfThePlatformGroup() {
    when(client.listUsersInGroup(any(ListUsersInGroupRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(ListUsersInGroupResponse
            .builder().users(user("sub-1"), user("sub-2"))
            .nextToken("page-2").build()))
        .thenReturn(CompletableFuture.completedFuture(ListUsersInGroupResponse
            .builder().users(user("sub-3")).build()));

    List<ExternalIdentity> members = await(provider.platformMembers());

    assertEquals(List.of(new ExternalIdentity(ISSUER, "sub-1"),
        new ExternalIdentity(ISSUER, "sub-2"),
        new ExternalIdentity(ISSUER, "sub-3")), members);
    ArgumentCaptor<ListUsersInGroupRequest> sent = ArgumentCaptor
        .forClass(ListUsersInGroupRequest.class);
    verify(client, times(2))
        .listUsersInGroup(sent.capture());
    assertNull(sent.getAllValues().get(0).nextToken());
    assertEquals("page-2", sent.getAllValues().get(1).nextToken());
    assertEquals(GROUP, sent.getAllValues().get(0).groupName());
    assertEquals(CognitoIdentityAdministration.GROUP_PAGE_SIZE,
        sent.getAllValues().get(0).limit());
  }

  @Test
  void listsNobodyWhenTheGroupIsEmpty() {
    when(client.listUsersInGroup(any(ListUsersInGroupRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(
            ListUsersInGroupResponse.builder().build()));

    assertEquals(List.of(), await(provider.platformMembers()));
  }

  @Test
  void refusesAGroupListingLongerThanThePageLimit() {
    when(client.listUsersInGroup(any(ListUsersInGroupRequest.class)))
        .thenReturn(CompletableFuture.completedFuture(ListUsersInGroupResponse
            .builder().users(user("sub-1")).nextToken("more").build()));

    assertEquals(AccessError.Code.IDENTITY_UNAVAILABLE,
        failureOf(provider.platformMembers()));
    verify(client, times(CognitoIdentityAdministration.MAX_GROUP_PAGES))
        .listUsersInGroup(any(ListUsersInGroupRequest.class));
  }

  @Test
  void translatesAPersonUnknownToTheProviderOnEveryCall() {
    failEveryCall(UserNotFoundException.builder().message("sdk").build());

    Map<String, AccessError.Code> codes = everyCall().entrySet().stream()
        .filter(call -> !call.getKey().equals("create"))
        .collect(Collectors.toMap(Map.Entry::getKey,
            call -> failureOf(call.getValue())));

    assertEquals(6, codes.size());
    codes.values().forEach(code -> assertEquals(
        AccessError.Code.IDENTITY_NOT_FOUND, code));
  }

  @Test
  void translatesAnUnwrappedFailureOfTheFutureToo() {
    failEveryCall(new CompletionException(
        UserNotFoundException.builder().message("sdk").build()));

    assertEquals(AccessError.Code.IDENTITY_NOT_FOUND,
        failureOf(provider.deactivate(ANA)));
  }

  @Test
  void hidesTheDetailOfAnUnexpectedProviderFailure() {
    failEveryCall(InvalidParameterException.builder()
        .message("secret sdk detail").build());

    assertEveryCallFailsWith(AccessError.Code.IDENTITY_UNAVAILABLE);
    Uni<?> pending = provider.reactivate(ANA);
    AccessError error = assertThrows(AccessError.class, () -> await(pending));
    assertFalse(error.getMessage().contains("secret"));
  }

  @Test
  void treatsATimeoutAsTheProviderBeingUnavailable() {
    failEveryCall(ApiCallTimeoutException.create(5000));

    assertEquals(AccessError.Code.IDENTITY_UNAVAILABLE,
        failureOf(provider.endSessions(ANA)));
  }

  @Test
  void treatsAFailureWrappedWithoutCauseAsUnavailable() {
    failEveryCall(new CompletionException("no cause", null));

    assertEquals(AccessError.Code.IDENTITY_UNAVAILABLE,
        failureOf(provider.addToPlatformGroup(ANA)));
  }

  private record Pool() implements IdentityProviderConfig {

    @Override
    public String userPoolId() {
      return POOL;
    }

    @Override
    public String issuer() {
      return ISSUER;
    }
  }
}
