'use client';

import {
  CButton,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { useId } from 'react';

import { PartnerUsage, type PartnerUsageProps } from './partner-usage';

export interface PartnerUsageDialogProps extends PartnerUsageProps {
  readonly onClose: () => void;
}

/** Onde o parceiro é usado: os processos e as versões publicadas que o citam. */
export function PartnerUsageDialog({
  api,
  partner,
  onClose,
}: Readonly<PartnerUsageDialogProps>) {
  const titleId = useId();
  return (
    <CModal aria-labelledby={titleId} onClose={onClose} visible>
      <CModalHeader>
        <CModalTitle id={titleId}>{`Onde ${partner.name} é usado`}</CModalTitle>
      </CModalHeader>
      <CModalBody>
        <PartnerUsage api={api} partner={partner} />
        <p className="small text-body-secondary mt-3 mb-0">
          Só contam as versões publicadas: o rascunho que cita o parceiro passa
          a contar quando for publicado.
        </p>
      </CModalBody>
      <CModalFooter>
        <CButton color="secondary" onClick={onClose} type="button">
          Fechar
        </CButton>
      </CModalFooter>
    </CModal>
  );
}
