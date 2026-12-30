'use client';

import type { BlockCatalog } from './block-catalog';
import type { OpenedReady } from './load-opened-process';
import type { Graph } from './model/blocks';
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
}: Readonly<ReadyEditorProps>) {
  const { active, generation, catalog } = workspace;
  const { source, refresh } = catalog;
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
  return (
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
    />
  );
}
