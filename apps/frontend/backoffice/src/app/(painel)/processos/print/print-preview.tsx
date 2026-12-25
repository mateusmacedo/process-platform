import { cilChevronLeft, cilChevronRight } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';
import { useState } from 'react';

import { PrintPage } from './print-page';
import { type SheetFormat, sheetSize } from './print-paper';
import type { PrintPlan } from './print-plan';

/** Espaço da prévia na janela, em pixels; a folha encolhe até caber nele. */
const PREVIEW_SIZE = { width: 640, height: 560 } as const;

function previewZoom(format: SheetFormat): number {
  const { width, height } = sheetSize(format);
  return Math.min(1, PREVIEW_SIZE.width / width, PREVIEW_SIZE.height / height);
}

export interface PrintPreviewProps {
  readonly plan: PrintPlan;
}

/**
 * A prévia, uma folha por vez.
 *
 * WHY: cada folha é uma cópia do diagrama; montar todas só para conferir deixaria a janela lenta num processo grande.
 *
 * NOTE: mudar o papel, a escala ou os níveis pode tirar a folha que estava à mostra; aí aparece a última que existe.
 */
export function PrintPreview({ plan }: Readonly<PrintPreviewProps>) {
  const { sheets, format } = plan;
  const [chosen, setChosen] = useState(0);
  const last = sheets.length - 1;
  const index = Math.min(chosen, last);
  const sheet = sheets[index];
  return (
    <div className="d-grid gap-2">
      <div className="process-print-preview">
        <PrintPage
          id="process-print-preview"
          sheet={sheet}
          total={sheets.length}
          format={format}
          zoom={previewZoom(format)}
        />
      </div>
      <div className="d-flex justify-content-center align-items-center gap-2">
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          type="button"
          disabled={index === 0}
          onClick={() => setChosen(index - 1)}
        >
          <CIcon icon={cilChevronLeft} aria-hidden="true" className="me-1" />
          Folha anterior
        </CButton>
        <output className="small">{`Prévia da folha ${sheet.number}`}</output>
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          type="button"
          disabled={index === last}
          onClick={() => setChosen(index + 1)}
        >
          Próxima folha
          <CIcon icon={cilChevronRight} aria-hidden="true" className="ms-1" />
        </CButton>
      </div>
    </div>
  );
}
