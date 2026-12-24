import { CButton } from '@coreui/react';

import { useSignalRegistration } from '@/shared/process/signal-registration';
import { DeclarationsProvider } from '../declarations-context';
import { RunPrint } from '../print/run-print';
import { SubprocessBreadcrumb } from '../subprocess-breadcrumb';
import { RunCanvas } from './run-canvas';
import { RunLegend } from './run-legend';
import { RunStepPanel } from './run-step-panel';
import { type RunLevelsInput, useRunLevels } from './use-run-levels';

export interface RunLevelsProps extends RunLevelsInput {
  /** Oferece a impressão, ao lado dos outros controles do diagrama. */
  readonly printable: boolean;
}

/**
 * O desenho já lido: a legenda, a trilha dos subprocessos abertos, o nível atual com as marcas da execução e o painel
 * do bloco selecionado. A arrumação de cada nível (blocos arrastados, raias redimensionadas, "Organizar") vale só
 * nesta tela.
 */
export function RunLevels({
  document,
  states,
  takenExits,
  progress,
  details,
  printable,
}: Readonly<RunLevelsProps>) {
  const onRegisterSignal = useSignalRegistration();
  const {
    crumbs,
    path,
    level,
    key,
    marks,
    arrangement,
    selectedId,
    focus,
    block,
    selectedRef,
    touched,
    rearranged,
    handleNodesChange,
    selectBlock,
    openStep,
    resizeLaneOnScreen,
    organize,
    restore,
    openLevel,
  } = useRunLevels({ document, states, takenExits, progress, details });

  return (
    <div className="process-run-viewer">
      <RunLegend />
      <SubprocessBreadcrumb
        crumbs={crumbs}
        onOpenLevel={(depth) => openLevel(path.slice(0, depth))}
      />
      <div className="process-run-viewer__tools">
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          onClick={organize}
        >
          Organizar
        </CButton>
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          disabled={!rearranged}
          onClick={restore}
        >
          Voltar ao desenho
        </CButton>
        {printable ? (
          <RunPrint
            document={document}
            states={states}
            takenExits={takenExits}
            progress={progress}
          />
        ) : null}
        <span className="small text-body-secondary">
          Arrastar os blocos e as bordas das raias só arruma esta tela; o
          desenho publicado não muda.
        </span>
      </div>
      {level.nodes.length === 0 ? (
        <output className="d-block small text-body-secondary mb-2">
          Este nível do processo não tem blocos desenhados.
        </output>
      ) : null}
      <div className="process-run-viewer__body">
        <div className="process-run-viewer__canvas">
          <DeclarationsProvider value={document.declarations}>
            <RunCanvas
              key={key}
              level={level}
              nodes={arrangement.nodes}
              lanes={arrangement.lanes}
              marks={marks}
              selectedId={selectedId}
              focus={focus}
              onNodesChange={handleNodesChange}
              onResizeLane={resizeLaneOnScreen}
              onOpenSubprocess={(nodeId) => openLevel([...path, nodeId])}
            />
          </DeclarationsProvider>
        </div>
        <RunStepPanel
          block={block}
          details={selectedRef ? details.get(selectedRef) : undefined}
          touched={touched}
          onSelectBlock={selectBlock}
          onOpenStep={openStep}
          onClose={() => selectBlock(null)}
          onRegisterSignal={onRegisterSignal}
        />
      </div>
    </div>
  );
}
