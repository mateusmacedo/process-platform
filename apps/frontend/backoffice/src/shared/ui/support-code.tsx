import { CButton } from '@coreui/react';
import { useState } from 'react';

type CopyOutcome = 'idle' | 'copied' | 'refused';

const COPY_LABELS: Readonly<Record<CopyOutcome, string>> = {
  idle: 'Copiar código',
  copied: 'Código copiado',
  refused: 'O navegador não deixou copiar',
};

async function copyText(text: string): Promise<CopyOutcome> {
  try {
    await navigator.clipboard.writeText(text);
    return 'copied';
  } catch {
    return 'refused';
  }
}

export interface SupportCodeProps {
  readonly code: string;
}

/** O código que a pessoa passa a quem atende, com o botão de copiar; é o que acha no log o pedido que falhou. */
export function SupportCode({ code }: Readonly<SupportCodeProps>) {
  const [outcome, setOutcome] = useState<CopyOutcome>('idle');
  return (
    <p className="small text-body-secondary mb-1">
      Código do atendimento: <code>{code}</code>{' '}
      <CButton
        className="p-0 align-baseline"
        color="link"
        onClick={() => void copyText(code).then(setOutcome)}
        size="sm"
        type="button"
      >
        {COPY_LABELS[outcome]}
      </CButton>
    </p>
  );
}
