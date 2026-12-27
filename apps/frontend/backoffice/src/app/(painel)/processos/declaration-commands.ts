import { type EditorDocument, updateLevel } from './editor-document';
import type { BlockData, Graph, GraphEdge, GraphNode } from './model/blocks';
import { type ItemRenaming, renameItemRefs } from './model/declaration-edits';
import {
  type Declarations,
  EMPTY_DECLARATIONS,
  type EventDefinitionType,
} from './model/declarations';
import { updateBlockData } from './model/editing';
import { chooseDeclaration } from './model/event-data';
import { EVENT_TYPE_SPECS } from './model/event-types';
import { messageChange } from './model/message-tasks';
import { type DataPick, withPinnedKeys } from './model/pinned-keys';
import type { ProcessPath } from './model/subprocess';
import type { DocumentChange } from './use-document-history';

export type DeclarationsUpdate = (declarations: Declarations) => Declarations;

export type GraphUpdate = <N extends GraphNode, E extends GraphEdge>(
  graph: Graph<N, E>,
) => Graph<N, E>;

export interface DeclarationChange {
  readonly update: DeclarationsUpdate;
  /** Junta a digitação seguida no mesmo campo num passo só do desfazer. */
  readonly key?: string;
  /** O item de dados que mudou de id: os objetos de dados do desenho passam a apontar para o novo, no mesmo passo. */
  readonly renamedItem?: ItemRenaming;
  /** O que muda no desenho no mesmo passo, como a conexão dos blocos que usavam a do contrato. */
  readonly updateGraph?: GraphUpdate;
}

export interface NewDeclarationChange {
  readonly nodeId: string;
  /** A definição do evento que passa a usar a declaração criada; sem ela, quem a usa é a tarefa de mensagem. */
  readonly definitionId?: string;
  readonly type: EventDefinitionType;
  readonly name: string;
  /** Vazio quando a pessoa não informou e no sinal e na mensagem, que não têm código. */
  readonly code: string;
  /** O que muda no bloco antes da escolha, no mesmo passo: a definição que passa a usar a declaração. */
  readonly patch?: Partial<BlockData>;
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
 * NOTE: criar uma declaração a partir de um evento ou de uma tarefa grava a declaração e a escolha dela num passo só.
 */
export function createDeclarationCommands({
  changeDocument,
  createId,
  path,
}: Readonly<DeclarationCommandsParams>) {
  function changeDeclarations(change: DeclarationChange) {
    const { update, key, renamedItem, updateGraph } = change;
    changeDocument({
      key,
      update: (document) => {
        const changed = withDeclarations(document, update);
        const declared =
          updateGraph === undefined
            ? changed
            : { ...changed, graph: updateGraph(changed.graph) };
        if (renamedItem === undefined) {
          return declared;
        }
        const { graph } = declared;
        return {
          ...declared,
          graph: renameItemRefs({ graph, ...renamedItem }),
        };
      },
    });
  }

  function createDeclarationFor(change: NewDeclarationChange) {
    const { nodeId, definitionId, type, name } = change;
    const id = createId();
    const code = change.code.trim();
    const { listKey, codeMember } = EVENT_TYPE_SPECS[type];
    const declaration = {
      id,
      name: name.trim(),
      ...(codeMember !== undefined && code !== '' && { [codeMember]: code }),
    };
    changeDocument({
      update: (document) => {
        const current = document.declarations ?? EMPTY_DECLARATIONS;
        const declarations = {
          ...current,
          [listKey]: [...current[listKey], declaration],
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
            const data = { ...node.data, ...change.patch };
            const chosen =
              definitionId === undefined
                ? messageChange({ node, messageRef: id, declarations })
                : chooseDeclaration({
                    data,
                    declarations,
                    definitionId,
                    ref: id,
                  });
            return updateBlockData({
              graph,
              nodeId,
              patch: { ...change.patch, ...chosen },
            });
          },
        });
      },
    });
  }

  /** NOTE: as definições leem os dados do processo principal, seja qual for o canvas aberto. */
  function pinDataKeys(pick: DataPick) {
    changeDocument({
      update: (document) =>
        updateLevel({
          document,
          path: [],
          update: (graph) => withPinnedKeys({ graph, pick }),
        }),
    });
  }

  return { changeDeclarations, createDeclarationFor, pinDataKeys };
}
