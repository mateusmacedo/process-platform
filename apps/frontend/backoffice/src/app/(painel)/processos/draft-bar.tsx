import { cilReload, cilSave } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CSpinner } from '@coreui/react';
import type { ReactNode } from 'react';
import type { DraftStatus } from './use-draft';

export interface DraftBarProps {
  readonly status: DraftStatus;
  readonly everSaved: boolean;
  /** A pessoa pode gravar o rascunho; sem isso, não há "Salvar rascunho" e a barra avisa que a tela não grava. */
  readonly canSave: boolean;
  readonly onSave: () => void;
  /** Ações depois do salvamento, como a publicação do processo do catálogo. */
  readonly children?: ReactNode;
}

type StatusTextParams = Pick<DraftBarProps, 'status' | 'everSaved'>;

const READ_ONLY_TEXT =
  'Você só pode ler este processo: o que mudar aqui não é gravado.';

function statusText(params: Readonly<StatusTextParams>) {
  const { status, everSaved } = params;
  switch (status) {
    case 'saving':
      return 'Salvando…';
    case 'failed':
      return 'Falha ao salvar o rascunho. A edição continua aqui.';
    case 'saved':
      return 'Rascunho salvo no servidor.';
    case 'unsaved':
      return everSaved ? 'Alterações não salvas.' : 'Rascunho ainda não salvo.';
  }
}

/** Estado do rascunho e o salvamento explícito, que aceita processo completo ou incompleto. */
export function DraftBar({
  status,
  everSaved,
  canSave,
  onSave,
  children,
}: Readonly<DraftBarProps>) {
  const failed = status === 'failed';
  const tone = failed ? 'text-danger-emphasis' : 'text-body-secondary';
  return (
    <div className="d-flex flex-wrap align-items-center gap-2 mb-2">
      <output className={`small ${tone} ${canSave ? '' : 'me-auto'}`}>
        {canSave ? statusText({ status, everSaved }) : READ_ONLY_TEXT}
      </output>
      {canSave ? (
        <CButton
          color={failed ? 'danger' : 'primary'}
          variant={failed ? 'outline' : undefined}
          size="sm"
          className="ms-auto"
          disabled={status === 'saving' || status === 'saved'}
          onClick={onSave}
        >
          {status === 'saving' ? (
            <CSpinner size="sm" aria-hidden="true" className="me-1" />
          ) : (
            <CIcon
              icon={failed ? cilReload : cilSave}
              aria-hidden="true"
              className="me-1"
            />
          )}
          {failed ? 'Tentar novamente' : 'Salvar rascunho'}
        </CButton>
      ) : null}
      {children}
    </div>
  );
}
