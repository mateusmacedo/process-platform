import {
  CAlert,
  CButton,
  CFormCheck,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { useId, useState } from 'react';
import type { ConfirmRefusal } from './confirm-refusal';
import { runsLabel } from './report-selection';

export interface ConfirmDialogProps {
  readonly visible: boolean;
  readonly count: number;
  readonly fromVersion: number;
  readonly toVersion: number;
  readonly submitting: boolean;
  readonly refusal: ConfirmRefusal | null;
  readonly onCancel: () => void;
  readonly onConfirm: () => void;
}

/** O diálogo que avisa que a migração não volta atrás e exige a caixa "Entendo" antes de confirmar. */
export function ConfirmDialog(props: ConfirmDialogProps) {
  const { visible, submitting, onCancel, onConfirm } = props;
  const [understood, setUnderstood] = useState(false);
  const titleId = useId();
  return (
    <CModal
      aria-labelledby={titleId}
      visible={visible}
      onClose={onCancel}
      alignment="center"
    >
      <CModalHeader>
        <CModalTitle id={titleId}>Confirmar a migração</CModalTitle>
      </CModalHeader>
      <CModalBody>
        <p>
          {migratedSentence(props.count)} da versão {props.fromVersion} para a
          versão {props.toVersion}.
        </p>
        <CAlert color="warning">
          A migração não volta atrás. As execuções continuam na versão nova
          depois de migradas.
        </CAlert>
        <CFormCheck
          id="confirm-understood"
          label="Entendo que a migração não volta atrás"
          checked={understood}
          onChange={() => setUnderstood((value) => !value)}
        />
        {props.refusal === null ? null : (
          <CAlert color="danger">{props.refusal.text}</CAlert>
        )}
      </CModalBody>
      <CModalFooter>
        <CButton color="secondary" variant="outline" onClick={onCancel}>
          Cancelar
        </CButton>
        <CButton
          color="danger"
          disabled={!understood || submitting}
          onClick={onConfirm}
        >
          Migrar {runsLabel(props.count)}
        </CButton>
      </CModalFooter>
    </CModal>
  );
}

function migratedSentence(count: number): string {
  return count === 1
    ? 'Será migrada 1 execução'
    : `Serão migradas ${count} execuções`;
}
