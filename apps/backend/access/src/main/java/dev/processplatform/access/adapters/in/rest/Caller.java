package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.jwt.JsonWebToken;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.application.service.IdentifyPerson;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.Profile;
import io.quarkus.oidc.UserInfo;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Quem faz a requisição: a pessoa por trás do access token e se ela administra
 * a plataforma.
 *
 * <p>
 * NOTE: o token já chega validado pelo quarkus-oidc (assinatura, emissor,
 * client e validade); o nome e o e-mail vêm do endereço de perfil do provedor,
 * e a administração da plataforma, do grupo configurado.
 */
@ApplicationScoped
public class Caller {

  private final IdentifyPerson identifyPerson;
  private final AccessConfig config;
  private final JsonWebToken accessToken;
  private final UserInfo userInfo;
  private final SecurityIdentity identity;

  Caller(IdentifyPerson identifyPerson, AccessConfig config,
      JsonWebToken accessToken, UserInfo userInfo, SecurityIdentity identity) {
    this.identifyPerson = identifyPerson;
    this.config = config;
    this.accessToken = accessToken;
    this.userInfo = userInfo;
    this.identity = identity;
  }

  Uni<Person> person() {
    ExternalIdentity external = new ExternalIdentity(accessToken.getIssuer(),
        accessToken.getSubject());
    Profile profile = new Profile(userInfo.getString("name"),
        userInfo.getString("email"));
    return identifyPerson.execute(external, profile);
  }

  boolean platformAdmin() {
    return identity.hasRole(config.platformAdminGroup());
  }

  Uni<Actor> actor() {
    boolean platformAdmin = platformAdmin();
    return person().map(person -> new Actor(person.id(), platformAdmin));
  }
}
