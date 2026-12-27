'use client';

import {
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { useEffect, useId, useRef } from 'react';

import { ImportActions } from './import-actions';
import { ImportBody } from './import-body';
import { type ImportStepsParams, useImportSteps } from './use-import-steps';

export type ContractImportDialogProps = ImportStepsParams;

/** O diálogo que lê o arquivo de um contrato, mostra o que vem e aplica numa edição só. */
export function ContractImportDialog(
  props: Readonly<ContractImportDialogProps>,
) {
  const titleId = useId();
  const bodyRef = useRef<HTMLDivElement>(null);
  const steps = useImportSteps(props);
  const { step, refreshing } = steps;
  const opened = useRef(step);

  useEffect(() => {
    if (opened.current !== step) {
      opened.current = step;
      bodyRef.current?.focus();
    }
  }, [step]);

  return (
    <CModal
      visible
      scrollable
      size="lg"
      alignment="center"
      aria-labelledby={titleId}
      onClose={props.onClose}
    >
      <CModalHeader>
        <CModalTitle as="h2" id={titleId} className="fs-5">
          {refreshing ? 'Atualizar contrato' : 'Importar contrato'}
        </CModalTitle>
      </CModalHeader>
      <CModalBody>
        <div ref={bodyRef} tabIndex={-1}>
          <ImportBody steps={steps} />
        </div>
      </CModalBody>
      <CModalFooter>
        <ImportActions steps={steps} onCancel={props.onClose} />
      </CModalFooter>
    </CModal>
  );
}
