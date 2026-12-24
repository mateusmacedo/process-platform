import { type EditorDocument, updateLevel } from './editor-document';
import { type Declarations, EMPTY_DECLARATIONS } from './model/declarations';
import { updateBlockData } from './model/editing';
import { chooseError } from './model/event-data';
import type { ProcessPath } from './model/subprocess';
import type { DocumentChange } from './use-document-history';

export type DeclarationsUpdate = (declarations: Declarations) => Declarations;

export interface DeclarationChange {
  readonly update: DeclarationsUpdate;
  /** Junta a digitação seguida no mesmo campo num passo só do desfazer. */
  readonly key?: string;
}

export interface NewErrorChange {
  readonly nodeId: string;
  /** A definição do evento que passa a usar o erro criado. */
  readonly definitionId: string;
  readonly name: string;
  readonly errorCode: string;
}

export interface DeclarationCommandsParams {
  readonly changeDocument: (change: DocumentChange) => void;
  readonly createId: () => string;
  readonly path: ProcessPath;
}

function withDeclarations(
  document: EditorDocument,
  update: DeclarationsUpdate,
): EditorDocument {
  const current = document.declarations ?? EMPTY_DECLARATIONS;
  const next = update(current);
  return next === current ? document : { ...document, declarations: next };
}

/**
 * Comandos sobre as definições do processo, que valem para o documento inteiro e entram no desfazer junto do desenho.
 *
 * NOTE: criar um erro a partir de um evento grava o erro e a escolha dele num passo só.
 */
export function createDeclarationCommands({
  changeDocument,
  createId,
  path,
}: Readonly<DeclarationCommandsParams>) {
  function changeDeclarations({ update, key }: DeclarationChange) {
    changeDocument({
      key,
      update: (document) => withDeclarations(document, update),
    });
  }

  function createErrorFor(change: NewErrorChange) {
    const { nodeId, definitionId, name, errorCode } = change;
    const id = createId();
    const code = errorCode.trim();
    const error = { id, name: name.trim(), ...(code && { errorCode: code }) };
    changeDocument({
      update: (document) => {
        const current = document.declarations ?? EMPTY_DECLARATIONS;
        const declarations = {
          ...current,
          errors: [...current.errors, error],
        };
        const declared = withDeclarations(document, () => declarations);
        return updateLevel({
          document: declared,
          path,
          update: (graph) => {
            const node = graph.nodes.find((item) => item.id === nodeId);
            if (node === undefined) {
              return graph;
            }
            const patch = chooseError({
              data: node.data,
              declarations,
              definitionId,
              errorRef: id,
            });
            return updateBlockData({ graph, nodeId, patch });
          },
        });
      },
    });
  }

  return { changeDeclarations, createErrorFor };
}
