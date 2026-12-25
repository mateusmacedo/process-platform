import {
  CButton,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { useId } from 'react';

import { ErrorState } from '@/shared/ui/states';
import { LevelRuler } from './level-ruler';
import { PrintJob } from './print-job';
import type { PrintLevel } from './print-levels';
import { PrintOptions } from './print-options';
import { MAX_SHEETS } from './print-plan';
import { PrintPreview } from './print-preview';
import {
  type PrintDialogState,
  type PrintSource,
  usePrintDialog,
} from './use-print-dialog';

function sheetCountText(count: number): string {
  return count === 1
    ? 'A impressão tem 1 folha.'
    : `A impressão tem ${count} folhas.`;
}

interface EmptyLevelsProps {
  readonly levels: readonly PrintLevel[];
}

/** O aviso de cada nível marcado que não tem o que imprimir. */
function EmptyLevels({ levels }: Readonly<EmptyLevelsProps>) {
  return levels.map((level) => (
    <output
      key={level.key}
      className="d-block alert alert-warning small py-2 mb-0"
    >
      <strong>{level.name}</strong>: este nível não tem elementos para imprimir.
    </output>
  ));
}

function PreparingSheets() {
  return (
    <output className="d-block small text-body-secondary">
      Preparando as folhas…
    </output>
  );
}

interface PrintResultProps {
  readonly state: PrintDialogState;
}

/** O que a escolha dá: as folhas na prévia, a espera do desenho, o limite de folhas ou a falha da medida. */
function PrintResult({ state }: Readonly<PrintResultProps>) {
  const { plan, phase } = state;
  if (state.failed) {
    return (
      <ErrorState
        message="Não foi possível preparar as folhas."
        detail="O diagrama não ficou pronto a tempo. Tente de novo; se continuar, marque menos níveis."
        onRetry={state.retry}
      />
    );
  }
  if (state.chosen.size === 0) {
    return (
      <p className="small text-body-secondary mb-0">
        Marque ao menos um nível para imprimir.
      </p>
    );
  }
  if (state.isMeasuring) {
    return <PreparingSheets />;
  }
  if (!state.hasPlan) {
    return null;
  }
  return (
    <>
      <output className="d-block small fw-semibold">
        {sheetCountText(plan.sheets.length)}
      </output>
      {state.isTooLong ? (
        <div role="alert" className="alert alert-warning small py-2 mb-0">
          {`O limite é de ${MAX_SHEETS} folhas por impressão. Diminua a escala, escolha um papel maior ou marque menos níveis.`}
        </div>
      ) : null}
      {phase === 'preparing' ? <PreparingSheets /> : null}
      <PrintPreview plan={plan} />
    </>
  );
}

export interface PrintDialogProps extends PrintSource {
  readonly onClose: () => void;
}

/**
 * Impressão do diagrama em folhas: a pessoa escolhe o papel, a orientação, a escala e os níveis, vê quantas folhas são
 * e confere cada uma antes de mandar para a janela de impressão do navegador.
 *
 * NOTE: nada disso vai ao servidor; o que falha aparece aqui.
 */
export function PrintDialog({
  onClose,
  ...source
}: Readonly<PrintDialogProps>) {
  const titleId = useId();
  const state = usePrintDialog(source);
  const { phase } = state;
  return (
    <CModal
      visible
      size="xl"
      fullscreen="lg"
      aria-labelledby={titleId}
      onClose={onClose}
    >
      <CModalHeader>
        <CModalTitle id={titleId}>Imprimir o diagrama</CModalTitle>
      </CModalHeader>
      <CModalBody className="d-grid gap-3">
        <PrintOptions
          format={state.format}
          disabled={phase !== 'idle'}
          onChange={state.changeFormat}
          levels={state.levels}
          chosen={state.chosen}
          onChooseLevel={state.chooseLevel}
        />
        <EmptyLevels levels={state.emptyLevels} />
        <PrintResult state={state} />
        <p className="small text-body-secondary mb-0">
          O que não cabe numa folha continua na seguinte: a ligação cortada leva
          a mesma letra nas duas folhas e o número da outra. Na janela do
          navegador, mantenha a escala em 100%.
        </p>
        {state.unmeasured.map((level) => (
          <LevelRuler
            key={level.key}
            level={level}
            onMeasured={state.addMeasure}
          />
        ))}
        {phase === 'idle' ? null : (
          <PrintJob
            plan={state.plan}
            printing={phase === 'printing'}
            onReady={state.startPrinting}
            onDone={state.finishPrinting}
          />
        )}
      </CModalBody>
      <CModalFooter>
        <CButton color="secondary" type="button" onClick={onClose}>
          Fechar
        </CButton>
        <CButton
          color="primary"
          type="button"
          disabled={!state.canPrint}
          onClick={state.print}
        >
          Imprimir
        </CButton>
      </CModalFooter>
    </CModal>
  );
}
