import { useCallback, useState } from 'react';
import type { ContractReader } from '@/shared/api/contract-reading-contract';

import { ConfirmModal } from '@/shared/ui/confirm-modal';

import { BlockPicker, type PickerRequest } from './block-picker';
import { DefinitionsDialog } from './definitions/definitions-dialog';
import { FormBuilderDialog } from './form-builder/form-builder-dialog';
import { hasStepFields, kindOf } from './model/block-specs';
import type { ProcessIssue } from './model/issues';
import type { LibraryChoice } from './model/library-blocks';
import type { ProcessGraph } from './process-graph';
import type { ProcessEditorState } from './use-process-editor';

/**
 * Os diálogos do editor: o seletor de bloco filtrado, a confirmação do Limpar, o construtor do formulário de um bloco e
 * as definições do processo.
 *
 * NOTE: o construtor fecha quando o bloco dele sai do canvas ou deixa de ter campos, como ao desfazer a criação do bloco.
 */
export function useEditorDialogs(graph: ProcessGraph) {
  const [pickRequest, setPickRequest] = useState<PickerRequest | null>(null);
  const [confirmingClear, setConfirmingClear] = useState(false);
  const [formNodeId, setFormNodeId] = useState<string | null>(null);
  const [definitionsOpen, setDefinitionsOpen] = useState(false);
  const [definitionsIssue, setDefinitionsIssue] = useState<ProcessIssue>();
  const formNode = graph.nodes.find(
    (node) => node.id === formNodeId && hasStepFields(kindOf(node)),
  );
  if (formNodeId !== null && formNode === undefined) {
    setFormNodeId(null);
  }
  const requestPick = useCallback(
    (request: PickerRequest) => setPickRequest(request),
    [],
  );
  return {
    pickRequest,
    requestPick,
    closePick: () => setPickRequest(null),
    confirmingClear,
    askClear: () => setConfirmingClear(true),
    closeClear: () => setConfirmingClear(false),
    formNode,
    openForm: setFormNodeId,
    closeForm: () => setFormNodeId(null),
    definitionsOpen,
    openDefinitions: (issue?: ProcessIssue) => {
      setDefinitionsIssue(issue);
      setDefinitionsOpen(true);
    },
    closeDefinitions: () => setDefinitionsOpen(false),
    definitionsIssue,
  };
}

export type EditorDialogsState = ReturnType<typeof useEditorDialogs>;

interface PickBlockParams {
  readonly editor: ProcessEditorState;
  readonly request: PickerRequest | null;
  readonly kind: LibraryChoice;
}

/** Escolher um tipo no seletor: inserir na conexão ou criar ligado à saída, conforme o pedido. */
function pickBlock({ editor, request, kind }: PickBlockParams) {
  if (request?.purpose === 'edge') {
    editor.insertOnEdge({ edgeId: request.edgeId, kind });
  } else if (request?.purpose === 'output') {
    editor.addConnectedBlock({
      source: request.source,
      sourceHandle: request.sourceHandle,
      kind,
      position: request.position,
    });
  }
}

export interface EditorDialogsProps {
  readonly editor: ProcessEditorState;
  readonly dialogs: EditorDialogsState;
  /** A pessoa pode gravar o processo; sem isso, o construtor abre só para leitura. */
  readonly canSave: boolean;
  /** O nome do processo aberto, para o participante que é ele mesmo. */
  readonly processName?: string;
  readonly contractReader?: ContractReader;
}

export function EditorDialogs({
  editor,
  dialogs,
  canSave,
  processName,
  contractReader,
}: Readonly<EditorDialogsProps>) {
  const { formNode } = dialogs;
  return (
    <>
      <BlockPicker
        graph={editor.graph}
        request={dialogs.pickRequest}
        onCancel={dialogs.closePick}
        onPick={(kind) => {
          pickBlock({ editor, request: dialogs.pickRequest, kind });
          dialogs.closePick();
        }}
      />
      <ConfirmModal
        visible={dialogs.confirmingClear}
        title="Limpar o canvas"
        confirmLabel="Limpar"
        confirmColor="danger"
        onCancel={dialogs.closeClear}
        onConfirm={() => {
          editor.clear();
          dialogs.closeClear();
        }}
      >
        Todos os blocos e conexões deste canvas serão removidos. Use Desfazer
        para recuperar o conteúdo.
      </ConfirmModal>
      {formNode === undefined ? null : (
        <FormBuilderDialog
          key={formNode.id}
          node={formNode}
          issues={editor.issues.filter((issue) => issue.nodeId === formNode.id)}
          editor={editor}
          readOnly={!canSave}
          onClose={dialogs.closeForm}
        />
      )}
      {dialogs.definitionsOpen ? (
        <DefinitionsDialog
          declarations={editor.declarations}
          graph={editor.document.graph}
          issues={editor.issues}
          editor={editor}
          readOnly={!canSave}
          onClose={dialogs.closeDefinitions}
          issue={dialogs.definitionsIssue}
          processName={processName}
          contractReader={contractReader}
        />
      ) : null}
    </>
  );
}
