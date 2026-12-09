import type { ProcessApi } from '@/shared/api/process-api';
import type { ProcessSummary } from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';

import {
  type ApiDraftStore,
  createApiDraftStore,
  type DraftConflict,
} from './api-draft-store';
import type {
  CallableSource,
  CallableVersionReading,
  CallableVersionRequest,
} from './callable-processes';
import { textOfPayload } from './document-payload';
import type { CallableProcess } from './model/subprocess-call';
import type { LatestVersion } from './publication';

/** O que a página precisa para abrir um processo no editor, já lido do serviço. */
export interface OpenedReady {
  readonly kind: 'ready';
  readonly store: ApiDraftStore;
  readonly latest: LatestVersion | undefined;
  /** Os outros processos em uso com versão ativa, que um subprocesso pode chamar, e a leitura do texto de cada versão. */
  readonly callable: CallableSource;
}

export type OpenedProcess =
  | { readonly kind: 'none' }
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | OpenedReady;

export interface LoadOpenedParams {
  readonly api: ProcessApi;
  readonly workspaceId: string;
  readonly process: ProcessSummary;
  /** Os outros processos em uso, de onde saem os que um subprocesso pode chamar. */
  readonly others: readonly ProcessSummary[];
  readonly onConflict: (conflict: DraftConflict | null) => void;
  readonly onSaved: () => void;
}

interface VersionOf {
  readonly api: ProcessApi;
  readonly workspaceId: string;
  readonly process: ProcessSummary;
}

/**
 * A última versão publicada do processo; `undefined` sem versão ou quando a leitura falha, o que só tira o aviso de
 * "sem alterações" e a chamada do processo por um subprocesso.
 */
async function readLatest(
  params: VersionOf,
): Promise<LatestVersion | undefined> {
  const { api, workspaceId, process } = params;
  if (process.lastVersion === null) {
    return undefined;
  }
  const result = await api.readVersion({
    workspaceId,
    processId: process.id,
    version: process.lastVersion,
  });
  if (!result.ok) {
    return undefined;
  }
  return {
    version: result.value.version.number,
    sourceRevision: result.value.version.sourceRevision,
    documentText: textOfPayload(result.value.document),
  };
}

/** As versões ativas do processo; `null` sem nenhuma ou quando a leitura falha, o que só tira o processo da lista. */
async function readCallable(
  params: VersionOf,
): Promise<CallableProcess | null> {
  const { api, workspaceId, process } = params;
  const result = await api.listVersions({
    workspaceId,
    processId: process.id,
  });
  if (!result.ok) {
    return null;
  }
  const versions = result.value
    .filter((version) => version.active)
    .map((version) => version.number);
  if (versions.length === 0) {
    return null;
  }
  return { definitionId: process.id, name: process.name, versions };
}

interface ReadCallableVersionParams extends CallableVersionRequest {
  readonly api: ProcessApi;
  readonly workspaceId: string;
}

/** O desenho de uma versão de outro processo, lido do serviço quando a pessoa a escolhe no subprocesso. */
async function readCallableVersion(
  params: ReadCallableVersionParams,
): Promise<CallableVersionReading> {
  const { api, workspaceId, definitionId, version } = params;
  const result = await api.readVersion({
    workspaceId,
    processId: definitionId,
    version,
  });
  if (!result.ok) {
    return { kind: 'failed', message: processErrorMessage(result.error) };
  }
  return { kind: 'ready', documentText: textOfPayload(result.value.document) };
}

/** Lê o rascunho, a última versão e os processos chamáveis do processo que vai abrir no editor. */
export async function loadOpenedProcess(
  params: LoadOpenedParams,
): Promise<OpenedProcess> {
  const { api, workspaceId, process, others, onConflict, onSaved } = params;
  const callableOthers = others.filter(
    (other) => other.id !== process.id && other.lastVersion !== null,
  );
  const [draft, latest, callable] = await Promise.all([
    api.readDraft({ workspaceId, processId: process.id }),
    readLatest({ api, workspaceId, process }),
    Promise.all(
      callableOthers.map((other) =>
        readCallable({ api, workspaceId, process: other }),
      ),
    ),
  ]);
  if (!draft.ok) {
    return { kind: 'failed', message: processErrorMessage(draft.error) };
  }
  const store = createApiDraftStore({
    api,
    workspaceId,
    processId: process.id,
    draft: draft.value,
    onConflict,
    onSaved,
  });
  const processes = callable.filter((item) => item !== null);
  return {
    kind: 'ready',
    store,
    latest,
    callable: {
      processes,
      readVersion: (request) =>
        readCallableVersion({ api, workspaceId, ...request }),
    },
  };
}
