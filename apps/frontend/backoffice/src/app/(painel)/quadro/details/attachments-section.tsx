import { useId, useState } from 'react';

import type { BoardCommands } from '../board-commands';
import type { BoardCard } from '../model/board';
import { ReadMore } from '../read-more';
import { AttachmentFileInput } from './attachment-file-input';
import { AttachmentLinkForm } from './attachment-link-form';
import { AttachmentList } from './attachment-list';
import { useCardAttachments } from './use-card-readings';

export interface AttachmentsSectionProps {
  readonly card: BoardCard;
  readonly commands: Pick<BoardCommands, 'addAttachment' | 'removeAttachment'>;
}

interface DownloadRequest {
  /** Baixa o arquivo e devolve o motivo da falha, se houver. */
  readonly fetchFile: (attachmentId: string) => Promise<string | undefined>;
  readonly attachmentId: string;
}

/**
 * Anexos do card: links e arquivos pequenos, com abrir, baixar e remover. No quadro do serviço, a lista é lida à
 * parte e o arquivo é baixado quando a pessoa pede.
 */
export function AttachmentsSection({
  card,
  commands,
}: Readonly<AttachmentsSectionProps>) {
  const headingId = useId();
  const [downloadFailure, setDownloadFailure] = useState<string | null>(null);
  const { attachments, count, download, pages } = useCardAttachments(card);
  const cardId = card.id;

  async function downloadWith({ fetchFile, attachmentId }: DownloadRequest) {
    setDownloadFailure(null);
    const failure = await fetchFile(attachmentId);
    setDownloadFailure(failure ?? null);
  }

  return (
    <section aria-labelledby={headingId}>
      <h3 id={headingId} className="h6">
        Anexos ({count})
      </h3>
      <AttachmentList
        attachments={attachments}
        onRemove={(attachmentId) =>
          commands.removeAttachment({ cardId, attachmentId })
        }
        onDownload={
          download
            ? (attachment) =>
                downloadWith({
                  fetchFile: download,
                  attachmentId: attachment.id,
                })
            : undefined
        }
      />
      {downloadFailure ? (
        <p className="small text-danger mb-2" role="alert">
          {downloadFailure}
        </p>
      ) : null}
      {pages ? (
        <ReadMore
          pages={pages}
          loadingLabel="Carregando os anexos…"
          moreLabel="Carregar mais anexos"
          retryLabel="Ler os anexos de novo"
        />
      ) : null}
      <AttachmentLinkForm
        onAdd={(link) => commands.addAttachment({ cardId, attachment: link })}
      />
      <AttachmentFileInput
        inService={download !== undefined}
        onAdd={(file) => commands.addAttachment({ cardId, attachment: file })}
      />
    </section>
  );
}
