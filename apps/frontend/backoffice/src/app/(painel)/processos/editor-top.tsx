import { useState } from 'react';

import type { EditorDialogsState } from './editor-dialogs';
import { EditorToolbar } from './editor-toolbar';
import { onlyMissingData } from './expectations/model/diagnose-data';
import { countIssues } from './model/issues';
import { PrintDialog } from './print/print-dialog';
import type { ProcessGraph } from './process-graph';
import { SimulationDialog } from './simulation-dialog';
import type { ProcessEditorState } from './use-process-editor';
import type { SampleSetService } from './use-sample-sets';
import type { ProcessSimulator } from './use-simulation';
import { ValidationNotice } from './validation-notice';

function hasSelectedItem(graph: ProcessGraph): boolean {
  const selectedNode = graph.nodes.some((node) => node.selected);
  const selectedEdge = graph.edges.some((edge) => edge.selected);
  return selectedNode || selectedEdge;
}

export interface EditorTopProps {
  readonly editor: ProcessEditorState;
  readonly dialogs: EditorDialogsState;
  readonly onFitView: () => void;
  /** Simula o desenho pelo serviço; sem ele, o editor não oferece a simulação. */
  readonly simulator?: ProcessSimulator;
  readonly samples?: SampleSetService;
  /** Abre o histórico do rascunho, que a página desenha fora do editor para sobreviver à volta. */
  readonly onShowHistory?: () => void;
  readonly onAssist?: () => void;
  readonly assisting?: boolean;
}

/** Barra de ações e o resumo da validação, acima do editor, e a simulação e a impressão que ela abre. */
export function EditorTop({
  editor,
  dialogs,
  onFitView,
  simulator,
  samples,
  onShowHistory,
  onAssist,
  assisting,
}: Readonly<EditorTopProps>) {
  const { graph } = editor;
  const [simulating, setSimulating] = useState(false);
  const [printing, setPrinting] = useState(false);
  return (
    <>
      <EditorToolbar
        canUndo={editor.canUndo}
        canRedo={editor.canRedo}
        hasSelection={hasSelectedItem(graph)}
        selectedNodes={graph.nodes.filter((node) => node.selected).length}
        isEmpty={graph.nodes.length === 0}
        issueCount={countIssues(editor.issues)}
        onUndo={editor.undo}
        onRedo={editor.redo}
        onDuplicate={editor.duplicateSelected}
        onDelete={editor.deleteSelected}
        onAlign={editor.align}
        onDistribute={editor.distribute}
        onAutoLayout={editor.autoLayout}
        onFitView={onFitView}
        onClear={dialogs.askClear}
        onSimulate={simulator ? () => setSimulating(true) : undefined}
        simulatesWithErrors={onlyMissingData({
          document: editor.document,
          issues: editor.issues,
          levelPath: editor.path,
        })}
        onShowHistory={onShowHistory}
        onPrint={() => setPrinting(true)}
        onAssist={onAssist}
        assisting={assisting}
      />
      <ValidationNotice validation={editor.validation} />
      {simulating && simulator ? (
        <SimulationDialog
          document={editor.document}
          simulator={simulator}
          samples={samples}
          onClose={() => setSimulating(false)}
        />
      ) : null}
      {printing ? (
        <PrintDialog
          document={editor.document}
          openPath={editor.path}
          onClose={() => setPrinting(false)}
        />
      ) : null}
    </>
  );
}
