package dev.processplatform.access.adapters.in.rest;

import java.util.Map;

import dev.processplatform.access.core.domain.model.MemberAttributes;
import jakarta.validation.constraints.NotNull;

/**
 * NOTE: {@code attributes} são todos os atributos do membro depois da mudança;
 * o que não vem sai. O formato das chaves e dos valores é regra do núcleo.
 */
public record MemberAttributesRequest(
    @NotNull Map<String, String> attributes) {

  MemberAttributes described() {
    return new MemberAttributes(attributes);
  }
}
