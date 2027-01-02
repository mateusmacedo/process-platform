'use client';

import '@xyflow/react/dist/style.css';
import { CAlert } from '@coreui/react';
import { useReactFlow } from '@xyflow/react';
import { useImperativeHandle, useRef, useState } from 'react';
import { useSwitchGuard } from '@/core/session/switch-guards';
import { AssistedRuleProvider } from './assisted-rule/assisted-rule-scope';
import { BlockPalette } from './block-palette';
import { DeclarationsProvider } from './declarations-context';
import { DefinitionsButton } from './definitions/definitions-button';
import type { CanvasPreview } from './description/canvas-preview';
import { DescriptionPanel } from './description/description-panel';
import { EditorDialogs, useEditorDialogs } from './editor-dialogs';
import { toEditorDocument } from './editor-document';
import { EditorDraftBar } from './editor-draft-bar';
import type { EditorOpening } from './editor-opening';
import { EditorTop } from './editor-top';
import { ExpectationsProvider } from './expectations/expectations-context';
import { cascadeOffset } from './insert-cascade';
import type { Point } from './model/blocks';
import { isDeclarationIssue, type ProcessIssue } from './model/issues';
import type { LibraryChoice } from './model/library-blocks';
import { ProcessCanvas } from './process-canvas';
import type { ProcessEditorProps } from './process-editor';
import { blockOrigin } from './process-graph';
import { ProcessSearch } from './process-search';
import { LanesEditor } from './properties/lanes-editor';
import { PropertiesPanel } from './properties/properties-panel';
import { SubprocessBreadcrumb } from './subprocess-breadcrumb';
import { type DraftStore, useDraft } from './use-draft';
import { useEditorFocus } from './use-editor-focus';
import { useEditorShortcuts } from './use-editor-shortcuts';
import {
  type ProcessEditorState,
  useProcessEditor,
} from './use-process-editor';
import { WHOLE_DRAWING_VIEW } from './whole-drawing-view';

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
    | 'samples'
    | 'onShowHistory'
    | 'contractReader'
    | 'canSave'
    | 'description'
    | 'onAssist'
  > {
  readonly opening: EditorOpening;
  readonly store: DraftStore;
  readonly processName?: string;
}

// NOTE: `insertions` conta as inserções pelo `+` desde que o editor abriu, para a cascata não depender de quantos
// blocos existem.
export function EditorLayout({
  opening,
  store,
  publication,
  guardRef,
  validator,
  simulator,
  samples,
  onShowHistory,
  contractReader,
  canSave = true,
  processName,
  description,
  onAssist,
}: Readonly<EditorLayoutProps>) {
  const [preview, setPreview] = useState<CanvasPreview | null>(null);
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
  const showsProperties =
    description === undefined ||
    (description.mode === 'instruct' && preview === null);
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
    <AssistedRuleProvider editor={editor} draft={draft} canSave={canSave}>
      <ExpectationsProvider
        editorChange={editor.editorChange}
        levelPath={editor.path}
        simulator={simulator}
        validator={validator}
        replaceDocument={(next) =>
          editor.changeDocument({
            update: () => toEditorDocument(next),
          })
        }
      >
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
            samples={samples}
            onShowHistory={onShowHistory}
            onAssist={onAssist}
            assisting={description !== undefined}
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
                    preview={preview ?? undefined}
                  />
                </div>
              </div>
              <div className="process-editor__properties">
                {description ? (
                  <DescriptionPanel
                    session={description}
                    editor={editor}
                    draft={draft}
                    onPreview={setPreview}
                  />
                ) : null}
                {showsProperties ? (
                  <PropertiesPanel
                    graph={graph}
                    lanes={editor.path.length === 0 ? editor.lanes : []}
                    issues={editor.issues}
                    commands={commands}
                    owner={editor.owner}
                  />
                ) : null}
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
      </ExpectationsProvider>
    </AssistedRuleProvider>
  );
}

/**
 * Editor visual de processos: biblioteca, canvas, propriedades e barra de ações sobre o mesmo estado.
 *
 * NOTE: lido uma vez, na montagem; depois disso o rascunho só muda quando o usuário salva.
 */
