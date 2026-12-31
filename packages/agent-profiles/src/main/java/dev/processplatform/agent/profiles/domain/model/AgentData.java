package dev.processplatform.agent.profiles.domain.model;

import java.util.Optional;

/**
 * Um dado que o perfil lê ou escreve, por nome lógico.
 *
 * @param quotedFrom o dado lido de onde o valor é copiado, letra por letra
 */
public record AgentData(
    String id,
    String title,
    String description,
    AgentDataType type,
    Optional<String> quotedFrom) {
}
