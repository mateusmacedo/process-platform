import { cilPrint } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useState } from 'react';

import type { StepStates } from '@/shared/process/step-marks';
import type { ProcessDocument } from '../model/document';
import { PrintDialog } from './print-dialog';

export interface RunPrintProps extends StepStates {
  readonly document: ProcessDocument;
}

/**
 * A entrada da impressão no diagrama da execução: sai o desenho da versão, com as marcas de por onde a execução passou.
 *
 * NOTE: os blocos arrastados na tela não mudam a impressão, porque a arrumação do diagrama vale só para a tela.
 */
export function RunPrint({
  document,
  states,
  takenExits,
  progress,
}: Readonly<RunPrintProps>) {
  const [open, setOpen] = useState(false);
  return (
    <div className="d-flex justify-content-end mb-2">
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        type="button"
        onClick={() => setOpen(true)}
      >
        <CIcon icon={cilPrint} aria-hidden="true" className="me-1" />
        Imprimir
      </CButton>
      {open ? (
        <PrintDialog
          document={document}
          run={{ states, takenExits, progress }}
          onClose={() => setOpen(false)}
        />
      ) : null}
    </div>
  );
}
