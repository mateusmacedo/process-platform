'use client';

import {
  CAlert,
  CButton,
  CModalBody,
  CModalFooter,
  CSpinner,
} from '@coreui/react';
import { useState } from 'react';

import {
  type SwitchGuard,
  useSwitchGuards,
} from '@/core/session/switch-guards';

/** Uma saída à espera da resposta sobre o que não foi salvo. */
export interface UnsavedSwitch {
  readonly pending: readonly SwitchGuard[];
  readonly proceed: () => void;
}

/** A resposta da pessoa em andamento. */
export interface UnsavedAnswer {
  readonly busy: boolean;
  readonly saveFailed: boolean;
  readonly discard: (question: UnsavedSwitch) => Promise<void>;
  readonly save: (question: UnsavedSwitch) => Promise<void>;
}

export function useUnsavedAnswer(): UnsavedAnswer {
  const guards = useSwitchGuards();
  const [busy, setBusy] = useState(false);
  const [saveFailed, setSaveFailed] = useState(false);

  function leave({ proceed }: UnsavedSwitch): void {
    guards?.clear();
    proceed();
  }

  /** WHY: o envio que já saiu termina antes de a pessoa sair; sem ele, a saída é na hora. */
  async function discard(question: UnsavedSwitch): Promise<void> {
    const discarding = question.pending.flatMap((guard) =>
      guard.discard ? [guard.discard()] : [],
    );
    if (discarding.length > 0) {
      setBusy(true);
      await Promise.all(discarding);
      setBusy(false);
    }
    leave(question);
  }

  async function save(question: UnsavedSwitch): Promise<void> {
    setBusy(true);
    setSaveFailed(false);
    const results = await Promise.all(
      question.pending.map((guard) => guard.save?.() ?? Promise.resolve(false)),
    );
    setBusy(false);
    if (results.every(Boolean)) {
      leave(question);
      return;
    }
    setSaveFailed(true);
  }

  return { busy, saveFailed, discard, save };
}

export interface UnsavedLabels {
  readonly warning: string;
  readonly discard: string;
  readonly save: string;
  readonly saveFailed: string;
}

export interface UnsavedQuestionProps {
  readonly question: UnsavedSwitch;
  readonly answer: UnsavedAnswer;
  readonly labels: UnsavedLabels;
  readonly onCancel: () => void;
}

/** O corpo e os botões da pergunta; "salvar" só aparece quando toda tela pendente sabe gravar. */
export function UnsavedQuestion({
  question,
  answer,
  labels,
  onCancel,
}: Readonly<UnsavedQuestionProps>) {
  const { busy, saveFailed } = answer;
  const canSave = question.pending.every((guard) => guard.save !== undefined);
  return (
    <>
      <CModalBody>
        <p className="mb-0">{labels.warning}</p>
        {saveFailed && (
          <CAlert className="mt-3 mb-0" color="danger">
            {labels.saveFailed}
          </CAlert>
        )}
      </CModalBody>
      <CModalFooter>
        <CButton
          color="secondary"
          disabled={busy}
          onClick={onCancel}
          type="button"
        >
          Cancelar
        </CButton>
        <CButton
          color="danger"
          disabled={busy}
          onClick={() => {
            void answer.discard(question);
          }}
          type="button"
          variant="outline"
        >
          {labels.discard}
        </CButton>
        {canSave && (
          <CButton
            color="primary"
            disabled={busy}
            onClick={() => {
              void answer.save(question);
            }}
            type="button"
          >
            {busy && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
            {labels.save}
          </CButton>
        )}
      </CModalFooter>
    </>
  );
}
