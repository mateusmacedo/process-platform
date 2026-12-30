package dev.processplatform.access.adapters.out.identity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletionException;

import org.jboss.logging.Logger;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.port.out.IdentityAdministration;
import dev.processplatform.access.core.domain.port.out.IdentityProfiles;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderAsyncClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminAddUserToGroupRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminCreateUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDisableUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminEnableUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminGetUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminRemoveUserFromGroupRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminUserGlobalSignOutRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeliveryMediumType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersInGroupRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UsernameExistsException;

/**
 * NOTE: o único lugar do serviço que conhece o Cognito. A pessoa é achada no
 * pool pelo {@code sub} como nome de usuário (o pool entra por e-mail, e o
 * Cognito aceita o {@code sub} no lugar dele); o emissor serve só de vínculo.
 * Toda chamada tem prazo, configurado em
 * {@code quarkus.cognito-user-pools.api-call-timeout}. A pessoa que não existe
 * e a que já existe viram erro de domínio sem log, porque são resposta
 * esperada, menos na leitura do perfil, em que o provedor não conhecer uma
 * identidade que acabou de entrar é anomalia e vai para o log. Qualquer outra
 * falha (rede, prazo, throttling, permissão) é logada uma vez, aqui, e vira
 * {@code identity_unavailable} sem a mensagem do SDK. A lista do grupo para em
 * {@link #MAX_GROUP_PAGES} páginas, em vez de devolver uma lista cortada em
 * silêncio.
 */
@ApplicationScoped
public class CognitoIdentityAdministration
    implements
      IdentityAdministration,
      IdentityProfiles {

  static final int GROUP_PAGE_SIZE = 60;
  static final int MAX_GROUP_PAGES = 20;
  private static final String EMAIL_VERIFIED = "email_verified";

  private static final Logger LOG = Logger
      .getLogger(CognitoIdentityAdministration.class);
  private static final String UNAVAILABLE = "O provedor de identidade não"
      + " respondeu. Tente de novo em instantes.";

  private final CognitoIdentityProviderAsyncClient client;
  private final IdentityProviderConfig identity;
  private final AccessConfig access;

  CognitoIdentityAdministration(CognitoIdentityProviderAsyncClient client,
      IdentityProviderConfig identity, AccessConfig access) {
    this.client = client;
    this.identity = identity;
    this.access = access;
  }

  @Override
  public Uni<ExternalIdentity> create(Profile profile) {
    if (profile.email().isEmpty()) {
      return Uni.createFrom().failure(
          AccessError.invalidInput("Informe o e-mail da pessoa."));
    }
    return Uni.createFrom().completionStage(
        () -> client.adminCreateUser(creation(profile)))
        .map(response -> identityOf(response.user()))
        .onFailure().transform(failure -> translated("create", failure));
  }

  // NOTE: o nome de usuário do pool é o e-mail, como em {@code creation}.
  @Override
  public Uni<ProviderAccount> findByEmail(String email) {
    AdminGetUserRequest request = AdminGetUserRequest.builder()
        .userPoolId(identity.userPoolId()).username(email).build();
    return Uni.createFrom()
        .completionStage(() -> client.adminGetUser(request))
        .map(response -> accountOf(response.userAttributes()))
        .onFailure().transform(failure -> translated("findByEmail", failure))
        .onFailure(CognitoIdentityAdministration::isIdentityNotFound)
        .recoverWithNull();
  }

  @Override
  public Uni<Profile> profileOf(ExternalIdentity person) {
    AdminGetUserRequest request = AdminGetUserRequest.builder()
        .userPoolId(identity.userPoolId()).username(person.subject()).build();
    return Uni.createFrom()
        .completionStage(() -> client.adminGetUser(request))
        .map(response -> profileFrom(person, response.userAttributes()))
        .onFailure().transform(failure -> translated("profileOf", failure))
        .onFailure(CognitoIdentityAdministration::isIdentityNotFound)
        .invoke(() -> LOG.warnf("Identity provider does not know a signed-in"
            + " identity operation=profileOf subject=%s", person.subject()));
  }

  @Override
  public Uni<Void> deactivate(ExternalIdentity person) {
    AdminDisableUserRequest request = AdminDisableUserRequest.builder()
        .userPoolId(identity.userPoolId()).username(person.subject()).build();
    return Uni.createFrom()
        .completionStage(() -> client.adminDisableUser(request))
        .replaceWithVoid()
        .onFailure().transform(failure -> translated("deactivate", failure));
  }

  @Override
  public Uni<Void> reactivate(ExternalIdentity person) {
    AdminEnableUserRequest request = AdminEnableUserRequest.builder()
        .userPoolId(identity.userPoolId()).username(person.subject()).build();
    return Uni.createFrom()
        .completionStage(() -> client.adminEnableUser(request))
        .replaceWithVoid()
        .onFailure().transform(failure -> translated("reactivate", failure));
  }

  @Override
  public Uni<Void> endSessions(ExternalIdentity person) {
    AdminUserGlobalSignOutRequest request = AdminUserGlobalSignOutRequest
        .builder().userPoolId(identity.userPoolId())
        .username(person.subject()).build();
    return Uni.createFrom()
        .completionStage(() -> client.adminUserGlobalSignOut(request))
        .replaceWithVoid()
        .onFailure().transform(failure -> translated("endSessions", failure));
  }

  @Override
  public Uni<Void> addToPlatformGroup(ExternalIdentity person) {
    AdminAddUserToGroupRequest request = AdminAddUserToGroupRequest.builder()
        .userPoolId(identity.userPoolId()).username(person.subject())
        .groupName(access.platformAdminGroup()).build();
    return Uni.createFrom()
        .completionStage(() -> client.adminAddUserToGroup(request))
        .replaceWithVoid().onFailure().transform(
            failure -> translated("addToPlatformGroup", failure));
  }

  @Override
  public Uni<Void> removeFromPlatformGroup(ExternalIdentity person) {
    AdminRemoveUserFromGroupRequest request = AdminRemoveUserFromGroupRequest
        .builder().userPoolId(identity.userPoolId())
        .username(person.subject()).groupName(access.platformAdminGroup())
        .build();
    return Uni.createFrom()
        .completionStage(() -> client.adminRemoveUserFromGroup(request))
        .replaceWithVoid().onFailure().transform(
            failure -> translated("removeFromPlatformGroup", failure));
  }

  @Override
  public Uni<List<ExternalIdentity>> platformMembers() {
    return groupPage(null, 1, new ArrayList<>()).onFailure()
        .transform(failure -> translated("platformMembers", failure));
  }

  private Uni<List<ExternalIdentity>> groupPage(String token, int page,
      List<ExternalIdentity> found) {
    return Uni.createFrom()
        .completionStage(() -> client.listUsersInGroup(groupListing(token)))
        .flatMap(response -> {
          found.addAll(response.users().stream().map(this::identityOf)
              .toList());
          if (response.nextToken() == null) {
            return Uni.createFrom().item(found);
          }
          if (page >= MAX_GROUP_PAGES) {
            LOG.warnf("Platform group listing stopped at the page limit"
                + " pages=%d", page);
            return Uni.createFrom().failure(
                AccessError.identityUnavailable(UNAVAILABLE));
          }
          return groupPage(response.nextToken(), page + 1, found);
        });
  }

  private ListUsersInGroupRequest groupListing(String token) {
    return ListUsersInGroupRequest.builder()
        .userPoolId(identity.userPoolId())
        .groupName(access.platformAdminGroup()).limit(GROUP_PAGE_SIZE)
        .nextToken(token).build();
  }

  private AdminCreateUserRequest creation(Profile profile) {
    List<AttributeType> attributes = new ArrayList<>();
    attributes.add(attribute("email", profile.email()));
    attributes.add(attribute(EMAIL_VERIFIED, "true"));
    if (!profile.name().isEmpty()) {
      attributes.add(attribute("name", profile.name()));
    }
    return AdminCreateUserRequest.builder().userPoolId(identity.userPoolId())
        .username(profile.email()).userAttributes(attributes)
        .desiredDeliveryMediums(DeliveryMediumType.EMAIL).build();
  }

  private static AttributeType attribute(String name, String value) {
    return AttributeType.builder().name(name).value(value).build();
  }

  private static Profile profileFrom(ExternalIdentity person,
      List<AttributeType> attributes) {
    return new Profile(valueOf(attributes, "name"),
        confirmedEmail(person, attributes));
  }

  // WHY: o convite e o diretório acham a pessoa pelo e-mail. Aceitar um que ela
  // não confirmou deixaria alguém receber o convite feito a outra pessoa.
  private static String confirmedEmail(ExternalIdentity person,
      List<AttributeType> attributes) {
    String email = valueOf(attributes, "email");
    if (email.isEmpty()
        || Boolean.parseBoolean(valueOf(attributes, EMAIL_VERIFIED))) {
      return email;
    }
    LOG.warnf("Ignored an unconfirmed email operation=profileOf subject=%s",
        person.subject());
    return "";
  }

  private static String valueOf(List<AttributeType> attributes, String name) {
    return attributes.stream()
        .filter(attribute -> name.equals(attribute.name()))
        .map(AttributeType::value).findFirst().orElse("");
  }

  private static boolean isIdentityNotFound(Throwable failure) {
    return failure instanceof AccessError error
        && error.code() == AccessError.Code.IDENTITY_NOT_FOUND;
  }

  private ProviderAccount accountOf(List<AttributeType> attributes) {
    return new ProviderAccount(identityOf(attributes),
        Boolean.parseBoolean(valueOf(attributes, EMAIL_VERIFIED)));
  }

  private ExternalIdentity identityOf(UserType user) {
    return identityOf(user.attributes());
  }

  private ExternalIdentity identityOf(List<AttributeType> attributes) {
    Optional<String> subject = attributes.stream()
        .filter(attribute -> "sub".equals(attribute.name()))
        .map(AttributeType::value).findFirst();
    if (subject.isEmpty()) {
      LOG.warn("Identity provider answered a user without the sub attribute");
      throw AccessError.identityUnavailable(UNAVAILABLE);
    }
    return new ExternalIdentity(identity.issuer(), subject.get());
  }

  private static AccessError translated(String operation,
      Throwable failure) {
    Throwable cause = failure instanceof CompletionException
        && failure.getCause() != null ? failure.getCause() : failure;
    if (cause instanceof AccessError known) {
      return known;
    }
    if (cause instanceof UserNotFoundException) {
      return AccessError
          .identityNotFound("A pessoa não existe no provedor de identidade.");
    }
    if (cause instanceof UsernameExistsException) {
      return AccessError.identityExists(
          "A pessoa já existe no provedor de identidade.");
    }
    LOG.warnf(cause, "Identity provider call failed operation=%s", operation);
    return AccessError.identityUnavailable(UNAVAILABLE);
  }
}
