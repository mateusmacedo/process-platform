package dev.processplatform.access.core.domain.model;

/**
 * A chave dos agentes operadores do workspace, desligada por padrão (ADR 0067).
 *
 * <p>
 * NOTE: {@code version} é zero enquanto a chave nunca foi gravada.
 */
public record AgentOperators(boolean enabled, long version) {

  private static final long UNSAVED = 0;

  public static AgentOperators neverSaved() {
    return new AgentOperators(false, UNSAVED);
  }

  public AgentOperators switchedTo(boolean wanted) {
    return new AgentOperators(wanted, version);
  }

  public AgentOperators savedAs(long newVersion) {
    return new AgentOperators(enabled, newVersion);
  }
}
