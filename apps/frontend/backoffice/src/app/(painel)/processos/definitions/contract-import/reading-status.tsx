'use client';

import { CAlert, CButton } from '@coreui/react';

import type { ReadingState } from './use-contract-reading';

export interface ReadingStatusProps {
  readonly state: ReadingState<unknown>;
  /** O que o leitor de tela anuncia enquanto o serviço trabalha. */
  readonly progress: string;
  readonly onRetry: () => void;
}

/** O andamento, a recusa ou a falha de uma etapa da importação. */
export function ReadingStatus({
  state,
  progress,
  onRetry,
}: Readonly<ReadingStatusProps>) {
  return (
    <>
      <output className="d-block small text-body-secondary">
        {state.status === 'reading' ? progress : ''}
      </output>
      {state.status === 'failed' ? (
        <CAlert color="danger" role="alert" className="small mb-0 mt-2">
          {state.message}
          {state.retryable ? (
            <CButton
              type="button"
              color="link"
              size="sm"
              className="d-block p-0 mt-1"
              onClick={onRetry}
            >
              Tentar de novo
            </CButton>
          ) : null}
        </CAlert>
      ) : null}
    </>
  );
}
