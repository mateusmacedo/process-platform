'use client';

import { CButton } from '@coreui/react';

import type { ImportSteps } from './use-import-steps';

interface ActionsProps {
  readonly steps: ImportSteps;
  readonly onCancel: () => void;
}

/** O que o passo aberto deixa fazer. */
export function ImportActions({ steps, onCancel }: Readonly<ActionsProps>) {
  const { flow, step, selected, comparisonView } = steps;
  return (
    <>
      <CButton type="button" color="secondary" onClick={onCancel}>
        Cancelar
      </CButton>
      {step === 'file' ? null : (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          onClick={steps.back}
        >
          Voltar
        </CButton>
      )}
      {step === 'operations' ? (
        <CButton
          type="button"
          disabled={selected.size === 0}
          onClick={() => void flow.propose([...selected])}
        >
          Ver a prévia
        </CButton>
      ) : null}
      {step === 'refresh' && comparisonView ? (
        <CButton
          type="button"
          onClick={() => void flow.propose([...steps.choices.marked])}
        >
          Ver a prévia
        </CButton>
      ) : null}
      {step === 'preview' ? (
        <CButton
          type="button"
          disabled={steps.proposed === undefined}
          onClick={steps.use}
        >
          Usar no processo
        </CButton>
      ) : null}
    </>
  );
}
