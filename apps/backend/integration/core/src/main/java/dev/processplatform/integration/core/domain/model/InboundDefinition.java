package dev.processplatform.integration.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.IntegrationError.FieldRefusal;

/**
 * A definição de uma integração de entrada que a pessoa escreve. O tipo e o
 * alvo não mudam depois da criação; o nome e o ligada/desligada mudam.
 */
public record InboundDefinition(String name, InboundKind kind,
    InboundTarget target, boolean enabled) {

  public static final int MAX_NAME_LENGTH = 80;

  public static InboundDefinition of(String name, InboundKind kind,
      String boardId, String columnId, Boolean enabled) {
    List<FieldRefusal> refusals = new ArrayList<>();
    String cleanName = cleanName(name, refusals);
    if (kind == null) {
      refusals.add(new FieldRefusal("kind", "Escolha o tipo da integração."));
    }
    if (enabled == null) {
      refusals.add(new FieldRefusal("enabled",
          "Informe se a integração está ligada."));
    }
    InboundTarget target = targetFor(kind, boardId, columnId, refusals);
    if (!refusals.isEmpty()) {
      throw IntegrationError.inboundIntegrationInvalid(refusals);
    }
    return new InboundDefinition(cleanName, kind, target, enabled);
  }

  /** Troca o nome e o ligada/desligada; o tipo e o alvo ficam como estão. */
  public InboundDefinition withNameAndEnabled(String newName,
      Boolean newEnabled) {
    return of(newName, kind, target.boardId(), target.columnId(), newEnabled);
  }

  /** O resumo que a {@code Idempotency-Key} guarda, como no webhook. */
  public String fingerprint(String operation, String identifier) {
    return RequestFingerprint.of(operation, identifier, name, kind.name(),
        String.valueOf(target.boardId()), String.valueOf(target.columnId()),
        Boolean.toString(enabled));
  }

  private static String cleanName(String raw, List<FieldRefusal> refusals) {
    String name = raw == null ? "" : raw.strip();
    if (name.isEmpty()) {
      refusals.add(new FieldRefusal("name", "Informe o nome da integração."));
      return name;
    }
    if (name.length() > MAX_NAME_LENGTH) {
      refusals.add(new FieldRefusal("name",
          "O nome tem no máximo " + MAX_NAME_LENGTH + " caracteres."));
    }
    if (name.chars().anyMatch(Character::isISOControl)) {
      refusals.add(new FieldRefusal("name",
          "O nome não aceita quebra de linha nem caractere de controle."));
    }
    return name;
  }

  private static InboundTarget targetFor(InboundKind kind, String boardId,
      String columnId, List<FieldRefusal> refusals) {
    if (kind == null) {
      return new InboundTarget(null, null);
    }
    if (kind != InboundKind.CREATE_CARD) {
      if (boardId != null || columnId != null) {
        refusals.add(new FieldRefusal("target",
            actionOf(kind) + " não aceita quadro nem coluna."));
      }
      return new InboundTarget(null, null);
    }
    String board = blankToNull(boardId);
    String lane = blankToNull(columnId);
    if (board == null) {
      refusals.add(new FieldRefusal("boardId", "Informe o quadro do cartão."));
    }
    if (lane == null) {
      refusals.add(new FieldRefusal("columnId", "Informe a coluna do cartão."));
    }
    return new InboundTarget(board, lane);
  }

  private static String actionOf(InboundKind kind) {
    return switch (kind) {
      case CREATE_CARD -> "Criar cartão";
      case SIGNAL_RUN -> "Sinalizar execução";
      case PUBLISH_SIGNAL -> "Publicar sinal";
      case PUBLISH_MESSAGE -> "Publicar mensagem";
    };
  }

  private static String blankToNull(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    return value.strip();
  }
}
