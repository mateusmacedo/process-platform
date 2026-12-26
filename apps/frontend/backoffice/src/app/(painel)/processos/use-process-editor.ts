import { useMemo, useRef } from 'react';

import { createDataLinkCommands } from './data-link-commands';
import { createDeclarationCommands } from './declaration-commands';
import {
  type ClipboardRef,
  createBranchCommands,
  createEditCommands,
} from './edit-commands';
import { createEditorDocument } from './editor-document';
import { createMappingCommands } from './mapping-commands';
import type { Graph } from './model/blocks';
import { type Declarations, EMPTY_DECLARATIONS } from './model/declarations';
import type { Lane } from './model/document';
import { serializeDocument } from './model/draft';
import { ownerAt } from './model/subprocess';
import { createStepFieldCommands } from './step-field-commands';
import { createStructureCommands } from './structure-commands';
import { useConnectionCommands } from './use-connection-commands';
import { useDocumentHistory } from './use-document-history';
import {
  type DocumentValidator,
  type EditorValidation,
  useDocumentValidation,
} from './use-document-validation';
import { issuesAt, processErrorCount } from './validation-issues';

function defaultCreateId(): string {
  return crypto.randomUUID();
}

export interface UseProcessEditorParams {
  readonly initial: Graph;
  readonly lanes?: readonly Lane[];
  readonly declarations?: Declarations;
  readonly createId?: () => string;
  /** Valida o desenho a cada edição; sem ele, o editor não mostra problemas. */
  readonly validator?: DocumentValidator;
}

/**
 * Estado e comandos do editor: o que a barra, a biblioteca, o painel e o canvas chamam.
 *
 * NOTE: `owner` é o subprocesso dono do canvas aberto: as expressões de dentro leem as entradas que ele declara.
 */
export function useProcessEditor(params: UseProcessEditorParams) {
  const createId = params.createId ?? defaultCreateId;
  const history = useDocumentHistory(() =>
    createEditorDocument({
      graph: params.initial,
      lanes: params.lanes,
      declarations: params.declarations,
    }),
  );
  const clipboard: ClipboardRef = useRef(null);
  const { document, graph, change, changeDocument, path } = history;
  const owner = useMemo(
    () => ownerAt({ root: document.graph, path }),
    [document, path],
  );
  const text = useMemo(() => serializeDocument(document), [document]);
  const validation = useDocumentValidation({
    text,
    validator: params.validator,
  });
  const { result } = validation;
  const issues = useMemo(
    () => (result === null ? [] : issuesAt({ result, path })),
    [result, path],
  );
  const connections = useConnectionCommands({ graph, change, createId });
  const commands = createEditCommands({ change, createId, graph, clipboard });
  const branches = createBranchCommands({ change, createId });
  const stepFields = createStepFieldCommands({ change, createId });
  const mappings = createMappingCommands({ change, createId });
  const dataLinks = createDataLinkCommands({ change, createId });
  const structure = createStructureCommands({
    change,
    changeDocument,
    createId,
    path,
  });
  const definitions = createDeclarationCommands({
    changeDocument,
    createId,
    path,
  });

  const editorValidation: EditorValidation = {
    status: validation.status,
    failure: validation.failure,
    retry: validation.retry,
    adopt: validation.adopt,
    errors: result === null ? 0 : processErrorCount(result),
  };

  return {
    ...history,
    issues,
    validation: editorValidation,
    ...connections,
    ...commands,
    ...branches,
    ...stepFields,
    ...mappings,
    ...dataLinks,
    ...structure,
    ...definitions,
    declarations: document.declarations ?? EMPTY_DECLARATIONS,
    createId,
    owner,
  };
}

export type ProcessEditorState = ReturnType<typeof useProcessEditor>;
