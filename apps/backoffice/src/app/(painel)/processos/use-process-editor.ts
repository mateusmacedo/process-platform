import { useMemo, useRef } from 'react';

import {
  type ClipboardRef,
  createBranchCommands,
  createEditCommands,
} from './edit-commands';
import { createEditorDocument } from './editor-document';
import { createMappingCommands } from './mapping-commands';
import type { Graph } from './model/blocks';
import { type Lane, laneIssues } from './model/document';
import { ownerAt } from './model/subprocess';
import { levelIssues } from './model/validation';
import { createStepFieldCommands } from './step-field-commands';
import { createStructureCommands } from './structure-commands';
import { useConnectionCommands } from './use-connection-commands';
import { useDocumentHistory } from './use-document-history';

function defaultCreateId(): string {
  return crypto.randomUUID();
}

export interface UseProcessEditorParams {
  readonly initial: Graph;
  readonly lanes?: readonly Lane[];
  readonly createId?: () => string;
}

/** Estado e comandos do editor: o que a barra, a biblioteca, o painel e o canvas chamam. */
export function useProcessEditor(params: UseProcessEditorParams) {
  const createId = params.createId ?? defaultCreateId;
  const history = useDocumentHistory(() =>
    createEditorDocument({ graph: params.initial, lanes: params.lanes }),
  );
  const clipboard: ClipboardRef = useRef(null);
  const { document, graph, change, changeDocument, path, lanes } = history;
  const atRoot = path.length === 0;
  /** Subprocesso dono do canvas aberto: as expressões de dentro leem as entradas que ele declara. */
  const owner = useMemo(
    () => ownerAt({ root: document.graph, path }),
    [document, path],
  );
  // NOTE: as raias são do processo principal; os subprocessos não têm raias próprias.
  const issues = useMemo(
    () => [
      ...(atRoot ? laneIssues(lanes) : []),
      ...levelIssues({ graph, owner }),
    ],
    [atRoot, lanes, graph, owner],
  );
  const connections = useConnectionCommands({ graph, change, createId });
  const commands = createEditCommands({ change, createId, graph, clipboard });
  const branches = createBranchCommands({ change, createId });
  const stepFields = createStepFieldCommands({ change, createId });
  const mappings = createMappingCommands({ change, createId });
  const structure = createStructureCommands({
    change,
    changeDocument,
    createId,
    path,
  });

  return {
    ...history,
    issues,
    ...connections,
    ...commands,
    ...branches,
    ...stepFields,
    ...mappings,
    ...structure,
    owner,
  };
}

export type ProcessEditorState = ReturnType<typeof useProcessEditor>;
