import { cilFile, cilLink } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import { formatBytes } from '../model/attachments';

/** Um anexo na tela: um arquivo ou um link. */
export interface AttachmentItem {
  readonly id: string;
  readonly name: string;
  readonly kind: 'file' | 'link';
  /** O endereço do link, ou o arquivo guardado no navegador como `data:` URL; o arquivo do serviço não tem. */
  readonly url?: string;
  /** Tamanho do arquivo, em bytes; o link não tem. */
  readonly size?: number;
}

export interface AttachmentListProps {
  readonly attachments: readonly AttachmentItem[];
  readonly onRemove: (attachmentId: string) => void;
  /** Baixa o arquivo que não veio junto com o anexo, como o do serviço. */
  readonly onDownload?: (attachment: AttachmentItem) => void;
}

interface AttachmentLinkProps {
  readonly attachment: AttachmentItem;
  readonly onDownload?: (attachment: AttachmentItem) => void;
}

/** O link abre em outra aba; o arquivo é baixado com o nome original, junto ou à parte. */
function AttachmentLink({
  attachment,
  onDownload,
}: Readonly<AttachmentLinkProps>) {
  const isFile = attachment.kind === 'file';
  if (isFile && attachment.url === undefined && onDownload) {
    return (
      <CButton
        type="button"
        color="link"
        size="sm"
        className="p-0 text-truncate"
        aria-label={`Baixar ${attachment.name}`}
        onClick={() => onDownload(attachment)}
      >
        {attachment.name}
      </CButton>
    );
  }
  return (
    <a
      href={attachment.url}
      className="text-truncate"
      target="_blank"
      rel="noopener noreferrer"
      download={isFile ? attachment.name : undefined}
    >
      {attachment.name}
    </a>
  );
}

/** Anexos do card, com o tamanho de cada arquivo e o botão de remover. */
export function AttachmentList({
  attachments,
  onRemove,
  onDownload,
}: Readonly<AttachmentListProps>) {
  if (attachments.length === 0) {
    return null;
  }
  return (
    <ul className="list-unstyled d-grid gap-1 mb-2">
      {attachments.map((attachment) => (
        <li key={attachment.id} className="d-flex align-items-center gap-2">
          <CIcon
            icon={attachment.kind === 'file' ? cilFile : cilLink}
            aria-hidden="true"
          />
          <AttachmentLink attachment={attachment} onDownload={onDownload} />
          {attachment.size === undefined ? null : (
            <span className="small text-body-secondary text-nowrap">
              {formatBytes(attachment.size)}
            </span>
          )}
          <CButton
            type="button"
            color="danger"
            variant="ghost"
            size="sm"
            className="ms-auto py-0"
            aria-label={`Remover o anexo ${attachment.name}`}
            onClick={() => onRemove(attachment.id)}
          >
            Remover
          </CButton>
        </li>
      ))}
    </ul>
  );
}
