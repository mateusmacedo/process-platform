'use client';

import { CModal, CModalHeader, CModalTitle } from '@coreui/react';
import { useEffect, useId } from 'react';

import { useSwitchGuards } from '@/core/session/switch-guards';

import {
  type UnsavedLabels,
  UnsavedQuestion,
  type UnsavedSwitch,
  useUnsavedAnswer,
} from './unsaved-changes';

const LABELS: UnsavedLabels = {
  warning:
    'Há alterações que ainda não foram salvas. Se sair sem salvar, elas são descartadas.',
  discard: 'Sair sem salvar',
  save: 'Salvar e sair',
  saveFailed: 'Não foi possível salvar. Tente de novo ou saia sem salvar.',
};

export interface SignOutDialogProps {
  readonly question: UnsavedSwitch;
  readonly onClose: () => void;
}

/** A pergunta de quem pede "Sair" com alteração não salva; a sessão só é encerrada depois da resposta. */
export function SignOutDialog({
  question,
  onClose,
}: Readonly<SignOutDialogProps>) {
  const titleId = useId();
  const guards = useSwitchGuards();
  const answer = useUnsavedAnswer();
  useEffect(() => guards?.openDialog(), [guards]);
  return (
    <CModal
      aria-labelledby={titleId}
      backdrop={answer.busy ? 'static' : true}
      keyboard={!answer.busy}
      onClose={onClose}
      visible
    >
      <CModalHeader ariaCloseLabel="Fechar" closeButton={!answer.busy}>
        <CModalTitle id={titleId}>Alterações não salvas</CModalTitle>
      </CModalHeader>
      <UnsavedQuestion
        answer={answer}
        labels={LABELS}
        onCancel={onClose}
        question={question}
      />
    </CModal>
  );
}
