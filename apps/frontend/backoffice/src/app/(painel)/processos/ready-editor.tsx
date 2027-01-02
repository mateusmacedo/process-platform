'use client';

import { useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import { AdjustmentNotice } from './adjustment-notice';
import { AssistedRuleSessionProvider } from './assisted-rule/assisted-rule-scope';
import type { BlockCatalog } from './block-catalog';
import {
  createDescriptionSession,
  type DescriptionMode,
} from './description/description-session';
import {
  type ResumedRequest,
  useResumableDescription,
} from './description/use-resumable-description';
import type { OpenedReady } from './load-opened-process';
import type { Graph } from './model/blocks';
import { readAdjustmentRequest } from './process-address';
import { ProcessEditor } from './process-editor';
import type { ProcessPermissions } from './process-permissions';
import {
  type EditorPublication,
  type PublishKeys,
  publishDraft,
} from './publication';
import { useEditorServices } from './use-editor-services';
import type { ProcessWorkspace as Workspace } from './use-process-workspace';

interface ReadyEditorProps {
  readonly workspace: Workspace;
  readonly opened: OpenedReady;
  readonly sample: Graph;
  readonly keys: PublishKeys;
  readonly permissions: ProcessPermissions;
  readonly blocks: BlockCatalog;
  readonly onShowVersions: () => void;
  readonly onShowHistory: () => void;
  /** O processo aberto está sendo descrito. */
  readonly describing?: boolean;
  readonly onDescriptionClose?: () => void;
  /** A pessoa pode pedir mudanças ao processo aberto. */
  readonly canInstruct?: boolean;
}

/** O modo do pedido retomado, que era sempre de descrição antes de a guarda o dizer; sem pedido, a instrução. */
function modeOf(request: ResumedRequest | null): DescriptionMode {
  return request === null ? 'instruct' : (request.mode ?? 'describe');
}

/** O editor do processo aberto, remontado a cada troca de processo e a cada rascunho substituído por uma versão. */
export function ReadyEditor({
  workspace,
  opened,
  sample,
  keys,
  permissions,
  blocks,
  onShowVersions,
  onShowHistory,
  describing = false,
  onDescriptionClose = () => undefined,
  canInstruct = false,
}: Readonly<ReadyEditorProps>) {
  const { active, generation, catalog } = workspace;
  const [adjustment] = useState(readAdjustmentRequest);
  const [assisting, setAssisting] = useState(false);
  const { source, refresh } = catalog;
  const resumable = useResumableDescription({
    api: usePanelApi().assistance,
    workspaceId: source?.workspaceId,
    processId: active?.id,
  });
  const { validator, simulator, contractReader, samples } = useEditorServices({
    source,
    processId: active?.id,
  });
  if (active === undefined || source === null) {
    return null;
  }
  const { store } = opened;
  const publication: EditorPublication = {
    latest: opened.latest,
    versionCount: active.lastVersion ?? 0,
    publish: async (request) => {
      const outcome = await publishDraft({
        ...request,
        ...source,
        processId: active.id,
        store,
        keys,
      });
      if (outcome.kind === 'published') {
        workspace.markPublished({
          version: outcome.version,
          sourceRevision: store.revisionId(),
          documentText: request.documentText,
        });
        void refresh();
      }
      return outcome;
    },
    onShowVersions,
    canPublish: permissions.publish,
    callable: opened.callable,
  };
  const assistedRules = createDescriptionSession({
    api: source.api,
    workspaceId: source.workspaceId,
    processId: active.id,
    revisionNumber: store.revisionNumber,
    onClose: () => undefined,
  });
  const instructs = canInstruct && assisting;
  const description =
    describing || resumable.request || instructs
      ? createDescriptionSession({
          mode: describing ? 'describe' : modeOf(resumable.request),
          api: source.api,
          workspaceId: source.workspaceId,
          processId: active.id,
          revisionNumber: store.revisionNumber,
          onClose: () => {
            resumable.dismiss();
            setAssisting(false);
            onDescriptionClose();
          },
          resume: resumable.request ?? undefined,
        })
      : undefined;
  const requested =
    permissions.update && adjustment?.processId === active.id
      ? adjustment
      : null;
  return (
    <AssistedRuleSessionProvider value={assistedRules}>
      {requested ? (
        <AdjustmentNotice request={requested} store={store} />
      ) : null}
      <ProcessEditor
        key={`${active.id}:${generation}`}
        initial={sample}
        store={store}
        publication={publication}
        guardRef={workspace.guardRef}
        validator={validator}
        simulator={simulator}
        samples={samples}
        onShowHistory={onShowHistory}
        contractReader={contractReader}
        canSave={permissions.update}
        catalog={blocks}
        processName={active.name}
        description={description}
        onAssist={canInstruct ? () => setAssisting(true) : undefined}
        focusStepId={requested?.stepId}
      />
    </AssistedRuleSessionProvider>
  );
}
