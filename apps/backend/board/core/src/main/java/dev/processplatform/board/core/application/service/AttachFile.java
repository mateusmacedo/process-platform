package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentContent;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.AttachmentFiles;
import dev.processplatform.board.core.domain.port.out.Attachments;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import io.smallrye.mutiny.Uni;

/**
 * Anexa ao cartão o arquivo da pessoa que faz o pedido.
 *
 * <p>
 * NOTE: o armazenamento de arquivos não entra na transação da tabela (ADR
 * 0036). O arquivo é gravado antes, depois de conferido que o cartão o
 * aceita, e o anexo depois; quando a gravação do anexo falha, o arquivo é
 * apagado. Só uma queda do serviço entre as duas gravações deixa um arquivo
 * sem anexo, que nenhuma leitura alcança.
 */
public final class AttachFile {

  public static final BoardPermission REQUIRED = AttachmentWrites.REQUIRED;

  public record Command(CardTarget target, String name,
      AttachmentContent content) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(content, "content");
    }
  }

  private final AttachmentWrites writes;
  private final AttachmentFiles files;
  private final Supplier<AttachmentId> ids;

  public AttachFile(Grants grants, Cards cards, Attachments attachments,
      AttachmentFiles files, Supplier<AttachmentId> ids, Clock clock) {
    this.writes = new AttachmentWrites(grants, cards, attachments, clock);
    this.files = Objects.requireNonNull(files, "files");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  public Uni<Attachment> execute(Command command) {
    CardTarget target = command.target();
    return writes.authorize(target).flatMap(context -> {
      Authorship by = writes.authorship(target, context);
      Attachment attachment = Attachment.storedFile(ids.get(), target.card(),
          command.name(), command.content(), by);
      return writes.requireRoom(target, attachment, by)
          .flatMap(card -> files.store(target.workspace(), attachment,
              command.content()))
          .flatMap(stored -> addStoredFile(target, attachment, by, context));
    });
  }

  private Uni<Attachment> addStoredFile(CardTarget target,
      Attachment attachment,
      Authorship by, CommandContext context) {
    WorkspaceId workspace = target.workspace();
    return writes.add(target, attachment, by, context).onFailure()
        .call(failure -> files.discard(workspace, attachment))
        .call(saved -> discardIfAnswered(workspace, saved, attachment));
  }

  /**
   * WHY: outro pedido com a mesma chave gravou o anexo dele antes, e a
   * resposta é a dele; o arquivo deste pedido ficou sem anexo.
   */
  private Uni<Void> discardIfAnswered(WorkspaceId workspace, Attachment saved,
      Attachment sent) {
    if (saved.id().equals(sent.id())) {
      return Uni.createFrom().voidItem();
    }
    return files.discard(workspace, sent);
  }
}
