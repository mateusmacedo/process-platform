'use client';

import '@xyflow/react/dist/style.css';

import { CAlert } from '@coreui/react';
import { ReactFlowProvider, useReactFlow } from '@xyflow/react';
import { type Ref, useImperativeHandle, useRef, useState } from 'react';
import { useSwitchGuard } from '@/core/session/switch-guards';
import type { ContractReader } from '@/shared/api/contract-reading-contract';
import { useIsClient } from '@/shared/hooks/use-is-client';
import { type BlockCatalog, LOCAL_BLOCK_CATALOG } from './block-catalog';
import { BlockCatalogProvider } from './block-catalog-context';
import { BlockPalette } from './block-palette';
import {
  CallableProcessesProvider,
  NO_CALLABLE_PROCESSES,
} from './callable-processes';
import { DeclarationsProvider } from './declarations-context';
import { DefinitionsButton } from './definitions/definitions-button';
import { EditorDialogs, useEditorDialogs } from './editor-dialogs';
import { EditorDraftBar } from './editor-draft-bar';
import { type EditorOpening, openEditor } from './editor-opening';
import { EditorTop } from './editor-top';
import { cascadeOffset } from './insert-cascade';
import type { Graph, Point } from './model/blocks';
import { isDeclarationIssue, type ProcessIssue } from './model/issues';
import type { LibraryChoice } from './model/library-blocks';
import { ProcessCanvas } from './process-canvas';
import { blockOrigin } from './process-graph';
import { ProcessSearch } from './process-search';
import { LanesEditor } from './properties/lanes-editor';
import { PropertiesPanel } from './properties/properties-panel';
import type { EditorPublication } from './publication';
import { SubprocessBreadcrumb } from './subprocess-breadcrumb';
import type { DocumentValidator } from './use-document-validation';
import { type DraftStore, useDraft } from './use-draft';
import { useEditorFocus } from './use-editor-focus';
import { useEditorShortcuts } from './use-editor-shortcuts';
import {
  type ProcessEditorState,
  useProcessEditor,
} from './use-process-editor';
import type { ProcessSimulator } from './use-simulation';
import { WHOLE_DRAWING_VIEW } from './whole-drawing-view';

/** O que a tela em volta do editor precisa saber antes de trocar de processo. */
export interface EditorGuard {
  readonly hasChanges: boolean;
  /** Grava o rascunho; devolve `true` quando a gravação deu certo. */
  readonly save: () => Promise<boolean>;
}

export interface ProcessEditorProps {
  /** Processo de exemplo, aberto quando não há rascunho salvo. */
  readonly initial: Graph;
  /** Onde o rascunho é guardado: o serviço, pelo `ApiDraftStore`. */
  readonly store: DraftStore;
  /** Publicação do processo do catálogo; sem ela, o editor só salva o rascunho. */
  readonly publication?: EditorPublication;
  /** Recebe o estado do rascunho, para a tela confirmar a troca de processo com alteração não salva. */
  readonly guardRef?: Ref<EditorGuard>;
  /** Valida o desenho a cada edição pelo serviço; sem ele, o editor não mostra problemas. */
  readonly validator?: DocumentValidator;
  /** Os blocos que a biblioteca oferece, lidos do serviço; por padrão, os que o painel conhece. */
  readonly catalog?: BlockCatalog;
  /** Simula o desenho pelo serviço; sem ele, o editor não oferece a simulação. */
  readonly simulator?: ProcessSimulator;
  /** Lê o arquivo de um contrato; sem ele, o editor não oferece a importação. */
  readonly contractReader?: ContractReader;
  /**
   * A pessoa pode gravar o rascunho (`processes:update`). Sem isso o editor não oferece "Salvar rascunho" e avisa que
   * o que se muda na tela não é gravado. Por padrão, pode.
   */
  readonly canSave?: boolean;
  /** O nome do processo aberto, que o participante dele recebe na colaboração. */
  readonly processName?: string;
}

interface CanvasCenterParams {
  readonly canvas: HTMLDivElement;
  readonly toFlow: (point: Point) => Point;
}

/** Centro da área visível do canvas, nas coordenadas do processo. */
function canvasCenter({ canvas, toFlow }: Readonly<CanvasCenterParams>) {
  const rect = canvas.getBoundingClientRect();
  return toFlow({
    x: rect.left + rect.width / 2,
    y: rect.top + rect.height / 2,
  });
}

interface EditorSidebarProps {
  readonly editor: ProcessEditorState;
  readonly onFocusNode: (nodeId: string) => void;
  readonly onInsert: (kind: LibraryChoice) => void;
  readonly onOpenDefinitions: () => void;
}

/** Coluna da esquerda: busca, biblioteca e, no processo principal, as definições e as raias. */
function EditorSidebar({
  editor,
  onFocusNode,
  onInsert,
  onOpenDefinitions,
}: Readonly<EditorSidebarProps>) {
  return (
    <div className="process-editor__palette">
      <ProcessSearch graph={editor.graph} onSelect={onFocusNode} />
      <BlockPalette onAdd={onInsert} />
      {editor.path.length === 0 ? (
        <>
          <DefinitionsButton
            issues={editor.issues}
            onOpen={onOpenDefinitions}
          />
          <LanesEditor lanes={editor.lanes} commands={editor} />
        </>
      ) : null}
    </div>
  );
}

interface EditorLayoutProps
  extends Pick<
    ProcessEditorProps,
    | 'publication'
    | 'guardRef'
    | 'validator'
    | 'simulator'
    | 'contractReader'
    | 'canSave'
  > {
  readonly opening: EditorOpening;
  readonly store: DraftStore;
  readonly processName?: string;
}

// NOTE: `insertions` conta as inserções pelo `+` desde que o editor abriu, para a cascata não depender de quantos
// blocos existem.
function EditorLayout({
  opening,
  store,
  publication,
  guardRef,
  validator,
  simulator,
  contractReader,
  canSave = true,
  processName,
}: Readonly<EditorLayoutProps>) {
  const editor = useProcessEditor({
    initial: opening.graph,
    lanes: opening.lanes,
    declarations: opening.declarations,
    validator,
  });
  const draft = useDraft({
    document: editor.document,
    store,
    restored: opening.restored,
  });
  useSwitchGuard({
    hasChanges: canSave && draft.hasChanges,
    save: draft.save,
  });
  useImperativeHandle(
    guardRef,
    () => ({ hasChanges: canSave && draft.hasChanges, save: draft.save }),
    [canSave, draft.hasChanges, draft.save],
  );
  const { screenToFlowPosition, fitView } = useReactFlow();
  const canvasRef = useRef<HTMLDivElement>(null);
  const insertions = useRef(0);
  const { graph } = editor;
  const dialogs = useEditorDialogs(graph);
  const focus = useEditorFocus({ graph, selectOnly: editor.selectOnly });
  const commands = {
    ...editor,
    focusIssue: (issue: ProcessIssue) =>
      isDeclarationIssue(issue)
        ? dialogs.openDefinitions(issue)
        : focus.focusIssue(issue),
    focusBlock: focus.focusNode,
    requestInsertOnEdge: (edgeId: string) =>
      dialogs.requestPick({ purpose: 'edge', edgeId }),
    openFormBuilder: dialogs.openForm,
  };
  useEditorShortcuts({
    canvasRef,
    commands: editor,
    scope:
      dialogs.formNode === undefined && !dialogs.definitionsOpen
        ? 'canvas'
        : 'history',
  });

  function insertAtCenter(kind: LibraryChoice) {
    const canvas = canvasRef.current;
    if (!canvas) {
      return;
    }
    const center = canvasCenter({ canvas, toFlow: screenToFlowPosition });
    const offset = cascadeOffset(insertions.current);
    insertions.current += 1;
    const point = { x: center.x + offset, y: center.y + offset };
    editor.addBlock({ kind, position: blockOrigin(point) });
  }

  return (
    <div className="process-editor">
      {opening.unreadable ? (
        <CAlert color="warning" dismissible className="py-2 small">
          O rascunho salvo não pôde ser lido; o exemplo foi aberto no lugar.
        </CAlert>
      ) : null}
      {opening.adjusted > 0 ? (
        <CAlert color="info" dismissible className="py-2 small">
          {`O rascunho tinha ${opening.adjusted} valor(es) fora do formato atual, que foram convertidos ou removidos. Confira os blocos e salve de novo.`}
        </CAlert>
      ) : null}
      <EditorDraftBar
        validation={editor.validation}
        draft={draft}
        publication={publication}
        canSave={canSave}
      />
      <EditorTop
        editor={editor}
        dialogs={dialogs}
        simulator={simulator}
        onFitView={() => {
          void fitView(WHOLE_DRAWING_VIEW);
        }}
      />
      <DeclarationsProvider value={editor.declarations}>
        <div className="process-editor__body">
          <EditorSidebar
            editor={editor}
            onFocusNode={focus.focusNode}
            onInsert={insertAtCenter}
            onOpenDefinitions={() => dialogs.openDefinitions()}
          />
          <div className="process-editor__stage">
            <SubprocessBreadcrumb
              crumbs={editor.crumbs}
              onOpenLevel={editor.openLevel}
            />
            {editor.refusal ? (
              <CAlert
                color="danger"
                dismissible
                onClose={editor.dismissRefusal}
                className="py-2 small mb-2"
              >
                {editor.refusal}
              </CAlert>
            ) : null}
            <div ref={canvasRef} className="process-editor__canvas">
              <ProcessCanvas
                editor={editor}
                onRequestPick={dialogs.requestPick}
              />
            </div>
          </div>
          <div className="process-editor__properties">
            <PropertiesPanel
              graph={graph}
              lanes={editor.path.length === 0 ? editor.lanes : []}
              issues={editor.issues}
              commands={commands}
              owner={editor.owner}
            />
          </div>
        </div>
      </DeclarationsProvider>
      <EditorDialogs
        editor={editor}
        dialogs={dialogs}
        canSave={canSave}
        processName={processName}
        contractReader={contractReader}
      />
    </div>
  );
}

/**
 * Editor visual de processos: biblioteca, canvas, propriedades e barra de ações sobre o mesmo estado.
 *
 * NOTE: lido uma vez, na montagem; depois disso o rascunho só muda quando o usuário salva.
 */
function OpenedEditor({
  initial,
  store,
  publication,
  guardRef,
  validator,
  catalog,
  simulator,
  contractReader,
  canSave,
  processName,
}: Readonly<ProcessEditorProps>) {
  const [opening] = useState(() => openEditor({ store, sample: initial }));
  return (
    <ReactFlowProvider>
      <CallableProcessesProvider
        value={publication?.callable ?? NO_CALLABLE_PROCESSES}
      >
        <BlockCatalogProvider value={catalog ?? LOCAL_BLOCK_CATALOG}>
          <EditorLayout
            opening={opening}
            store={store}
            publication={publication}
            guardRef={guardRef}
            validator={validator}
            simulator={simulator}
            contractReader={contractReader}
            canSave={canSave}
            processName={processName}
          />
        </BlockCatalogProvider>
      </CallableProcessesProvider>
    </ReactFlowProvider>
  );
}

/**
 * Editor visual de processos. O canvas mede o navegador, então o editor só monta no cliente: o servidor e a hidratação
 * mostram o aviso de carregamento, e o HTML dos dois lados é o mesmo.
 */
export function ProcessEditor(props: Readonly<ProcessEditorProps>) {
  const isClient = useIsClient();
  if (!isClient) {
    return (
      <output className="d-block small text-body-secondary mb-3">
        Carregando o editor…
      </output>
    );
  }
  return <OpenedEditor {...props} />;
}
