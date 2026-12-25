import { useEffect, useEffectEvent, useRef } from 'react';
import { createPortal } from 'react-dom';

import { isolateSheets } from './isolate-sheets';
import { PrintPage } from './print-page';
import { pageRule } from './print-paper';
import type { PrintPlan } from './print-plan';

export interface PrintJobProps {
  readonly plan: PrintPlan;
  /** As folhas estão prontas, e a janela de impressão do navegador pode abrir. */
  readonly printing: boolean;
  /** Todas as folhas terminaram de se desenhar. */
  readonly onReady: () => void;
  /** A janela de impressão fechou, com ou sem a impressão. */
  readonly onDone: () => void;
}

/**
 * As folhas no tamanho do papel, fora da tela; enquanto a janela de impressão do navegador está aberta, só elas vão para
 * o papel.
 *
 * WHY: ficam direto no `body`, e não dentro da janela; a janela é fixa e com rolagem, e o navegador imprimiria só o
 * pedaço dela que aparece.
 *
 * WHY: a regra `@page` depende do papel escolhido, e o CSS não a aceita dentro de uma classe; ela existe só enquanto as
 * folhas estão montadas, para não mudar a impressão das outras telas.
 */
export function PrintJob({
  plan,
  printing,
  onReady,
  onDone,
}: Readonly<PrintJobProps>) {
  const { sheets, format } = plan;
  const hostRef = useRef<HTMLDivElement>(null);
  const pending = useRef(new Set(sheets.map((sheet) => sheet.number)));
  const finish = useEffectEvent(onDone);

  function markReady(sheetNumber: number) {
    pending.current.delete(sheetNumber);
    if (pending.current.size === 0) {
      onReady();
    }
  }

  useEffect(() => {
    if (!printing || !hostRef.current) {
      return;
    }
    const restorePage = isolateSheets(hostRef.current);
    const handleAfterPrint = () => finish();
    window.addEventListener('afterprint', handleAfterPrint);
    const frame = requestAnimationFrame(() => window.print());
    return () => {
      cancelAnimationFrame(frame);
      window.removeEventListener('afterprint', handleAfterPrint);
      restorePage();
    };
  }, [printing]);

  return createPortal(
    <div ref={hostRef} className="process-print" aria-hidden="true" inert>
      <style>{pageRule(format)}</style>
      {sheets.map((sheet) => (
        <PrintPage
          key={sheet.number}
          id={`process-print-sheet-${sheet.number}`}
          sheet={sheet}
          total={sheets.length}
          format={format}
          onReady={() => markReady(sheet.number)}
        />
      ))}
    </div>,
    document.body,
  );
}
