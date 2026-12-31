package dev.processplatform.access.core.domain.model;

import java.util.Objects;

/**
 * A versão do perfil que o cadastro guarda, com o título dela.
 *
 * <p>
 * NOTE: a versão publicada não muda (ADR 0067), então o título guardado é o do
 * catálogo.
 */
public record AgentProfileChoice(String name, int version, String title) {

  public AgentProfileChoice {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(title, "title");
  }
}
