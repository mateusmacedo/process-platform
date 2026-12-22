package dev.processplatform.integration.core.domain.model;

/**
 * O que a entrada precisa saber de uma integração ativa, achada pelo
 * {@code clientId} do token: o workspace, o id, o nome, o tipo e o alvo.
 *
 * <p>
 * NOTE: o núcleo não sabe se o token é válido; quem recebe a mensagem confere
 * o token, e depois pede esta leitura.
 */
public record ActiveInboundClient(WorkspaceId workspace, IntegrationId id,
    String name, InboundKind kind, InboundTarget target) {

  public static ActiveInboundClient of(InboundIntegration integration) {
    return new ActiveInboundClient(integration.workspace(), integration.id(),
        integration.definition().name(), integration.definition().kind(),
        integration.definition().target());
  }
}
