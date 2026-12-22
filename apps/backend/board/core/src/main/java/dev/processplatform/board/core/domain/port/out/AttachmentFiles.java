package dev.processplatform.board.core.domain.port.out;

import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentContent;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O armazenamento do conteúdo dos arquivos anexados, fora da tabela do
 * serviço (ADR 0036).
 *
 * <p>
 * NOTE: o arquivo é endereçado pelo workspace, pelo cartão e pelo id do
 * anexo. {@code store} grava o conteúdo, e gravar de novo o mesmo anexo
 * substitui o anterior. {@code read} emite o conteúdo gravado e falha quando
 * ele não existe. {@code discard} apaga o arquivo e nunca falha: apagar o que
 * não existe não faz nada, e a falha do armazenamento deixa o arquivo sem
 * anexo, registrado no log, sem desfazer o comando que já gravou.
 */
public interface AttachmentFiles {

  Uni<Void> store(WorkspaceId workspace, Attachment attachment,
      AttachmentContent content);

  Uni<byte[]> read(WorkspaceId workspace, Attachment attachment);

  Uni<Void> discard(WorkspaceId workspace, Attachment attachment);
}
