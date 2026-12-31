package dev.processplatform.access.core.domain.model;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

import dev.processplatform.agent.profiles.domain.model.AgentAction;
import dev.processplatform.agent.profiles.domain.model.AgentProfile;

/**
 * O agente operador de um workspace (ADR 0067). Não é membro: não tem papel nem
 * permissão, e não entra no diretório.
 *
 * <p>
 * NOTE: {@code version} é a versão gravada que foi lida, e zero para um agente
 * que ainda não foi gravado.
 */
public record Agent(AgentId id, String name, PersonId supervisor,
    AgentProfileChoice profile, ModelProvider provider, AgentScope scope,
    AgentStatus status, long version) {

  private static final long UNSAVED = 0;

  public Agent {
    Objects.requireNonNull(id, "id");
    name = DisplayName.require(name, "agente");
    Objects.requireNonNull(supervisor, "supervisor");
    Objects.requireNonNull(profile, "profile");
    Objects.requireNonNull(provider, "provider");
    Objects.requireNonNull(scope, "scope");
    Objects.requireNonNull(status, "status");
  }

  /** O agente novo, que nasce ativo, com o recorte conferido no perfil. */
  public static Agent register(AgentId id, AgentRegistration asked,
      AgentProfile profile) {
    return of(id, asked, profile, AgentStatus.ACTIVE, UNSAVED);
  }

  /** O cadastro trocado por inteiro; a situação e a revisão não mudam. */
  public Agent changedTo(AgentRegistration asked, AgentProfile newProfile) {
    return of(id, asked, newProfile, status, version);
  }

  private static Agent of(AgentId id, AgentRegistration asked,
      AgentProfile profile, AgentStatus status, long version) {
    return new Agent(id, asked.name(), asked.supervisor(),
        new AgentProfileChoice(profile.name(), profile.version(),
            profile.title()),
        ModelProvider.fromCode(asked.provider()),
        AgentScope.within(profile, asked), status, version);
  }

  /** A mesma normalização do nome de agrupamento. */
  public String normalizedName() {
    return name.strip().toLowerCase(Locale.ROOT);
  }

  public boolean supervisedBy(PersonId person) {
    return supervisor.equals(person);
  }

  public List<String> reads() {
    return scope.reads();
  }

  public List<String> writes() {
    return scope.writes();
  }

  public List<AgentAction> actions() {
    return scope.actions();
  }

  public Agent savedAs(long newVersion) {
    return new Agent(id, name, supervisor, profile, provider, scope, status,
        newVersion);
  }
}
