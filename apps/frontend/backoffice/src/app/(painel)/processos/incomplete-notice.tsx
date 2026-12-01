import { CAlert, CButton } from '@coreui/react';

export interface IncompleteNoticeProps {
  /** Nomes dos quadros que não deu para ler. */
  readonly boards: readonly string[];
  readonly onRetry: () => void;
}

/** Algum quadro não pôde ser lido: a lista mostra os outros, e o aviso diz que ela pode estar incompleta. */
export function IncompleteNotice({
  boards,
  onRetry,
}: Readonly<IncompleteNoticeProps>) {
  const names = boards.join(', ');
  const subject = boards.length === 1 ? 'o quadro' : 'os quadros';
  return (
    <CAlert
      className="d-flex flex-wrap align-items-center gap-2 py-2 small"
      color="warning"
    >
      <span>
        {`Não foi possível ler ${subject} ${names}. A lista pode estar incompleta.`}
      </span>
      <CButton
        className="ms-auto"
        color="secondary"
        onClick={onRetry}
        size="sm"
        type="button"
        variant="outline"
      >
        Tentar de novo
      </CButton>
    </CAlert>
  );
}
