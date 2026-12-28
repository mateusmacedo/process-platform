package dev.processplatform.access.adapters.in.rest;

import org.eclipse.microprofile.jwt.JsonWebToken;

import dev.processplatform.access.config.AccessConfig;
import dev.processplatform.access.core.application.service.IdentifyPerson;
import dev.processplatform.access.core.application.service.RefreshProfile;
import dev.processplatform.access.core.domain.model.Actor;
import dev.processplatform.access.core.domain.model.ExternalIdentity;
import dev.processplatform.access.core.domain.model.Person;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Quem faz a requisição: a pessoa por trás do access token e se ela administra
 * a plataforma.
 *
 * <p>
 * NOTE: o token já chega validado pelo quarkus-oidc (assinatura, emissor,
 * client e validade); o nome e o e-mail são os gravados, lidos do provedor no
 * cadastro e postos em dia só por {@link #refreshedPerson()}, e a
 * administração da plataforma vem do grupo configurado.
 */
@ApplicationScoped
public class Caller {

  private final IdentifyPerson identifyPerson;
  private final RefreshProfile refreshProfile;
  private final AccessConfig config;
  private final JsonWebToken accessToken;
  private final SecurityIdentity identity;

  Caller(IdentifyPerson identifyPerson, RefreshProfile refreshProfile,
      AccessConfig config, JsonWebToken accessToken,
      SecurityIdentity identity) {
    this.identifyPerson = identifyPerson;
    this.refreshProfile = refreshProfile;
    this.config = config;
    this.accessToken = accessToken;
    this.identity = identity;
  }

  Uni<Person> person() {
    return identifyPerson.execute(externalIdentity());
  }

  Uni<Person> refreshedPerson() {
    return refreshProfile.execute(externalIdentity());
  }

  private ExternalIdentity externalIdentity() {
    return new ExternalIdentity(accessToken.getIssuer(),
        accessToken.getSubject());
  }

  boolean platformAdmin() {
    return identity.hasRole(config.platformAdminGroup());
  }

  Uni<Actor> actor() {
    boolean platformAdmin = platformAdmin();
    return person().map(person -> new Actor(person.id(), platformAdmin));
  }
}
