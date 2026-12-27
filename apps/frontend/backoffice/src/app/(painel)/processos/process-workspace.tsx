'use client';

import { useMemo, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import {
  type DirectorySource,
  defaultWorkspaceReader,
  type WorkspaceDetailsReader,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';
import { ErrorState } from '@/shared/ui/states';
import {
  type ActiveProcessStore,
  createSessionActiveProcessStore,
} from './active-process-store';
import { ActivityChoicesProvider } from './activity-choices-context';
import type { BlockCatalog } from './block-catalog';
import { createCatalogActions } from './catalog-actions';
import { type CatalogDialog, CatalogDialogs } from './catalog-dialogs';
import { sampleDocument } from './document-payload';
import type { OpenedReady } from './load-opened-process';
import type { Graph } from './model/blocks';
import { ProcessEditor } from './process-editor';
import {
  type ProcessPermissions,
  useProcessPermissions,
} from './process-permissions';
import { ProcessSwitcher } from './process-switcher';
import {
  createPublishKeys,
  type EditorPublication,
  type PublishKeys,
  publishDraft,
} from './publication';
import { useActivityChoices } from './use-activity-choices';
import { useBlockCatalogReading } from './use-block-catalog';
import { useEditorServices } from './use-editor-services';
import {
  useProcessWorkspace,
  type ProcessWorkspace as Workspace,
} from './use-process-workspace';
import { WorkspaceNotices } from './workspace-notices';

export interface ProcessWorkspaceProps {
  /** Desenho com que nasce o processo novo: o menor fluxo completo. */
  readonly sample: Graph;
  /** Processo aberto por último nesta aba; por padrão, o `sessionStorage`. */
  readonly activeStore?: ActiveProcessStore;
  /** Os papéis e os membros do espaço, para o responsável das tarefas; por padrão, os do `access` do painel. */
  readonly people?: WorkspaceDetailsReader;
}

const NO_WORKSPACE_MESSAGE =
  'Escolha um espaço de trabalho para ver os processos.';

interface ReadyEditorProps {
  readonly workspace: Workspace;
  readonly opened: OpenedReady;
  readonly sample: Graph;
  readonly keys: PublishKeys;
  readonly permissions: ProcessPermissions;
  readonly blocks: BlockCatalog;
  readonly onShowVersions: () => void;
}

/** O editor do processo aberto, remontado a cada troca de processo e a cada rascunho substituído por uma versão. */
function ReadyEditor({
  workspace,
  opened,
  sample,
  keys,
  permissions,
  blocks,
  onShowVersions,
}: Readonly<ReadyEditorProps>) {
  const { active, generation, catalog } = workspace;
  const { source, refresh } = catalog;
  const { validator, simulator, contractReader } = useEditorServices({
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
      contractReader={contractReader}
      canSave={permissions.update}
      catalog={blocks}
      processName={active.name}
    />
  );
}

interface OpenProcessProps {
  readonly workspace: Workspace;
  readonly sample: Graph;
  readonly permissions: ProcessPermissions;
  readonly blocks: BlockCatalog;
  readonly onShowVersions: () => void;
}

/** O que a área do editor mostra: o vazio, a espera, a falha de abertura ou o editor do processo aberto. */
function OpenProcess({
  workspace,
  sample,
  permissions,
  blocks,
  onShowVersions,
}: Readonly<OpenProcessProps>) {
  const { active, opened } = workspace;
  const keys = useMemo(createPublishKeys, []);
  if (active === undefined) {
    return (
      <p className="text-body-secondary">
        Nenhum processo neste espaço. Crie um processo novo ou restaure um em
        Arquivados.
      </p>
    );
  }
  if (opened.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível abrir o processo."
        detail={opened.message}
        onRetry={workspace.retryOpen}
      />
    );
  }
  if (opened.kind !== 'ready') {
    return (
      <output className="d-block small text-body-secondary mb-3">
        Carregando o editor…
      </output>
    );
  }
  return (
    <ReadyEditor
      workspace={workspace}
      opened={opened}
      sample={sample}
      keys={keys}
      permissions={permissions}
      blocks={blocks}
      onShowVersions={onShowVersions}
    />
  );
}

interface WorkspaceOpeningProps {
  readonly workspace: Workspace;
}

/** Antes de o editor abrir: o catálogo ainda está sendo lido ou a leitura falhou e pode ser tentada de novo. */
function WorkspaceOpening({ workspace }: Readonly<WorkspaceOpeningProps>) {
  const { loadFailure, reload } = workspace.catalog;
  if (loadFailure !== null) {
    return (
      <ErrorState
        message="Não foi possível carregar os processos."
        detail={loadFailure.message}
        onRetry={() => {
          void reload();
        }}
      />
    );
  }
  return (
    <output className="d-block small text-body-secondary mb-3">
      Carregando o editor…
    </output>
  );
}

interface WorkspaceBodyProps extends ProcessWorkspaceProps {
  readonly activeStore: ActiveProcessStore;
}

/** O seletor, os avisos, o editor e as janelas do espaço de trabalho ativo. */
function WorkspaceBody({ sample, activeStore }: Readonly<WorkspaceBodyProps>) {
  const workspace = useProcessWorkspace({ activeStore });
  const permissions = useProcessPermissions();
  const blocks = useBlockCatalogReading(workspace.catalog.source);
  const activities = useActivityChoices(workspace.catalog.source);
  const newDocument = useMemo(() => sampleDocument(sample), [sample]);
  const actions = createCatalogActions({ workspace, newDocument });
  const [dialog, setDialog] = useState<CatalogDialog | null>(null);
  if (!workspace.ready) {
    return <WorkspaceOpening workspace={workspace} />;
  }
  const { opened } = workspace;
  return (
    <>
      <ProcessSwitcher
        live={workspace.live}
        active={workspace.active}
        latest={opened.kind === 'ready' ? opened.latest : undefined}
        archivedCount={workspace.archived.length}
        permissions={permissions}
        onSelect={workspace.requestOpen}
        onDuplicate={actions.duplicate}
        onOpenDialog={(kind) => setDialog({ kind })}
      />
      <WorkspaceNotices workspace={workspace} />
      <ActivityChoicesProvider value={activities}>
        <OpenProcess
          workspace={workspace}
          sample={sample}
          permissions={permissions}
          blocks={blocks}
          onShowVersions={() => setDialog({ kind: 'versions' })}
        />
      </ActivityChoicesProvider>
      <CatalogDialogs
        workspace={workspace}
        actions={actions}
        permissions={permissions}
        dialog={dialog}
        onDialog={setDialog}
      />
    </>
  );
}

/**
 * Página do editor com os processos do espaço de trabalho ativo, que vivem no serviço `process`: o seletor do processo
 * aberto, as ações de catálogo e o editor. Sem espaço ativo, só diz o que falta. Trocar de espaço recomeça a página.
 */
export function ProcessWorkspace({
  sample,
  activeStore,
  people = defaultWorkspaceReader,
}: Readonly<ProcessWorkspaceProps>) {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const [store] = useState(
    () => activeStore ?? createSessionActiveProcessStore(),
  );
  const directory = useMemo<DirectorySource | null>(
    () => (workspaceId === undefined ? null : { workspaceId, reader: people }),
    [workspaceId, people],
  );
  if (directory === null) {
    return (
      <output className="d-block text-body-secondary py-5 mb-3 text-center">
        {NO_WORKSPACE_MESSAGE}
      </output>
    );
  }
  return (
    <WorkspaceDirectoryProvider key={directory.workspaceId} source={directory}>
      <WorkspaceBody
        key={directory.workspaceId}
        sample={sample}
        activeStore={store}
      />
    </WorkspaceDirectoryProvider>
  );
}
