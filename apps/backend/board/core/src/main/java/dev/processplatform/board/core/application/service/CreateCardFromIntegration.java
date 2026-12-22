package dev.processplatform.board.core.application.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Cria o cartão pedido por um sistema de fora pela entrada externa (ADR 0048).
 * A chave de idempotência é {@code integrationId:senderKey}, gravada na mesma
 * transação do cartão pelo adaptador, então a repetição com a mesma chave
 * devolve
 * o cartão já criado e não cria outro. O autor é o sistema, com a integração na
 * causa ({@link CommandRequest#by}) e na correlação.
 *
 * <p>
 * WHY: a recusa de domínio (coluna travada, limite cheio, quadro ou coluna que
 * não existe) vira {@link Handling#refused}, e não exceção, para a mensagem ser
 * reconhecida sem repetir nem ir para a DLQ, como o marco recusado.
 */
public final class CreateCardFromIntegration {

  private static final Set<BoardError.Code> REFUSALS = Set.of(
      BoardError.Code.NOT_FOUND, BoardError.Code.INVALID_INPUT,
      BoardError.Code.INVALID_CARD_FIELDS, BoardError.Code.COLUMN_LOCKED,
      BoardError.Code.COLUMN_WIP_LIMIT, BoardError.Code.CARD_GUARDED_COLUMN,
      BoardError.Code.IDEMPOTENCY_KEY_REUSED);

  private static final String KEY_SEPARATOR = ":";
  private static final String FIELD_SEPARATOR = "\n";

  /** O pedido já validado pelo adaptador: quadro, coluna e chave de origem. */
  public record Command(WorkspaceId workspace, BoardId board, ColumnId column,
      String integrationId, String senderKey, String title, String description,
      String correlationId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(integrationId, "integrationId");
      Objects.requireNonNull(senderKey, "senderKey");
      Objects.requireNonNull(title, "title");
      Objects.requireNonNull(correlationId, "correlationId");
    }
  }

  private final CreateCard createCard;

  public CreateCardFromIntegration(CreateCard createCard) {
    this.createCard = Objects.requireNonNull(createCard, "createCard");
  }

  public Uni<Handling> execute(Command command) {
    CommandRequest request = new CommandRequest(keyOf(command),
        requestHashOf(command), command.correlationId(), ChainLink.person());
    CommandContext context = request.by(Actor.system());
    CreateCard.Command create = new CreateCard.Command(command.workspace(),
        command.board(), command.column(), command.title(),
        command.description(), request);
    return createCard.createFor(create, context)
        .map(view -> Handling.applied("cartão " + view.card().id().value()))
        .onFailure(CreateCardFromIntegration::isRefusal)
        .recoverWithItem(failure -> Handling
            .refused(((BoardError) failure).code().value()));
  }

  private static IdempotencyKey keyOf(Command command) {
    return new IdempotencyKey(command.integrationId() + KEY_SEPARATOR
        + command.senderKey());
  }

  /**
   * WHY: a repetição com a mesma chave e outro corpo é recusada pelo adaptador;
   * o hash do corpo é o que distingue a repetição do reuso.
   */
  private static String requestHashOf(Command command) {
    String canonical = String.join(FIELD_SEPARATOR, command.board().value(),
        command.column().value(), command.title(),
        command.description() == null ? "" : command.description());
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256")
          .digest(canonical.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException unavailable) {
      throw new IllegalStateException("SHA-256 indisponível", unavailable);
    }
  }

  private static boolean isRefusal(Throwable failure) {
    return failure instanceof BoardError error
        && REFUSALS.contains(error.code());
  }
}
