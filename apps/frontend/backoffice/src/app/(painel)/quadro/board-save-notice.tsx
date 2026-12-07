import { CAlert, CButton, CSpinner } from '@coreui/react';
import type { SaveActions } from './board-storage';
import type { SaveStatus } from './store/board-store';

interface ExitButtonProps {
  readonly label: string;
  /** A saída está em andamento: o botão trava e mostra o spinner. */
  readonly busy: boolean;
  readonly color: 'danger' | 'warning';
  readonly onClick: () => void;
}

function ExitButton({
  label,
  busy,
  color,
  onClick,
}: Readonly<ExitButtonProps>) {
  return (
    <CButton
      type="button"
      color={color}
      variant="outline"
      size="sm"
      disabled={busy}
      onClick={onClick}
    >
      {busy ? <CSpinner aria-hidden="true" className="me-2" size="sm" /> : null}
      {label}
    </CButton>
  );
}

export interface BoardSaveNoticeProps {
  readonly save: SaveStatus;
  readonly actions?: SaveActions;
}

/**
 * Aviso do comando que não chegou ao serviço, acima do quadro, com a nova tentativa. A edição continua valendo na tela
 * enquanto o aviso está aberto.
 */
export function BoardSaveNotice({
  save,
  actions,
}: Readonly<BoardSaveNoticeProps>) {
  if (save.kind !== 'failed') {
    return null;
  }
  return (
    <CAlert color="danger" className="py-2">
      <p className="mb-2">
        As últimas mudanças ainda não foram gravadas no servidor e só valem
        enquanto esta página estiver aberta. {save.message}
      </p>
      {actions ? (
        <ExitButton
          label="Tentar de novo"
          busy={save.busy}
          color="danger"
          onClick={actions.retry}
        />
      ) : null}
    </CAlert>
  );
}
