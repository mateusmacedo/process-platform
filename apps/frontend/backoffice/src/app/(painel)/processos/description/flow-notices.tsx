import { CAlert, CButton } from '@coreui/react';

const OBSOLETE = 'O rascunho mudou. A proposta foi descartada.';

const STALLED =
  'A resposta está demorando e o acompanhamento parou. O que já chegou continua aqui.';

interface StalledNoticeProps {
  readonly onRetry: () => void;
}

export function StalledNotice({ onRetry }: Readonly<StalledNoticeProps>) {
  return (
    <CAlert color="warning" className="py-2 small">
      <p className="mb-2">{STALLED}</p>
      <CButton type="button" size="sm" color="primary" onClick={onRetry}>
        Tentar de novo
      </CButton>
    </CAlert>
  );
}

interface FailureNoticeProps {
  readonly message: string;
}

export function FailureNotice({ message }: Readonly<FailureNoticeProps>) {
  if (message === '') {
    return null;
  }
  return (
    <CAlert color="danger" className="py-2 small">
      {message}
    </CAlert>
  );
}

interface ObsoleteNoticeProps {
  readonly onAsk: () => void;
}

export function ObsoleteNotice({ onAsk }: Readonly<ObsoleteNoticeProps>) {
  return (
    <CAlert color="warning" className="py-2 small">
      <p className="mb-2">{OBSOLETE}</p>
      <CButton type="button" size="sm" color="primary" onClick={onAsk}>
        Pedir de novo
      </CButton>
    </CAlert>
  );
}

/** A mudança já entrou no rascunho; a gaveta segue aberta para outra instrução. */
export function AppliedNotice() {
  return (
    <CAlert color="success" className="py-2 small">
      Mudança aplicada ao rascunho. Para voltar atrás, use Desfazer.
    </CAlert>
  );
}
