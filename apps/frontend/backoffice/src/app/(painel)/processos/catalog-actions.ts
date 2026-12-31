import type { ApiResult } from '@/shared/api/api-result';
import type { ProcessApi } from '@/shared/api/process-api';
import type {
  ProcessDocumentPayload,
  ProcessSummary,
} from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';
import {
  createIntentKeys,
  type IntentKeys,
} from '@/shared/hooks/use-intent-key';

import { DESCRIBED_DOCUMENT } from './description/described-document';
import { textOfPayload } from './document-payload';
import { neighborDefinition } from './open-process';
import type { ProcessWorkspace } from './use-process-workspace';

/** O que sobrou de uma ação: o motivo em PT-BR, pronto para a tela, ou `null` quando ela foi feita. */
export type ActionRefusal = string | null;

export interface DescribedCreation {
  readonly name: string;
  readonly onCreated: (processId: string) => void;
}

export interface CatalogActions {
  /** Cria o processo e abre, depois de confirmar a troca quando o rascunho aberto tem alteração não salva. */
  readonly create: (name: string) => Promise<ActionRefusal>;
  /** Cria o rascunho vazio que a descrição vai preencher e abre. */
  readonly createDescribed: (
    creation: DescribedCreation,
  ) => Promise<ActionRefusal>;
  readonly rename: (name: string) => Promise<ActionRefusal>;
  readonly describe: (description: string) => Promise<ActionRefusal>;
  /** Duplica o processo aberto e abre a cópia. */
  readonly duplicate: () => void;
  /** Arquiva o processo aberto e abre o vizinho dele na lista. */
  readonly archive: () => void;
  readonly restore: (processId: string) => void;
  /** Substitui o rascunho do processo aberto pelo desenho da versão e reabre o editor. */
  readonly openVersion: (version: number) => void;
}

/** O que as ações usam da página de processos. */
export type CatalogActionsWorkspace = Pick<
  ProcessWorkspace,
  | 'active'
  | 'live'
  | 'archived'
  | 'opened'
  | 'openProcess'
  | 'requestGuarded'
  | 'showNotice'
  | 'remount'
> & {
  readonly catalog: Pick<ProcessWorkspace['catalog'], 'source' | 'refresh'>;
};

export interface CatalogActionsParams {
  readonly workspace: CatalogActionsWorkspace;
  /** O desenho com que um processo novo nasce. */
  readonly newDocument: ProcessDocumentPayload;
  /** As chaves das gravações; vivem mais que as ações, para a nova tentativa repetir a chave. */
  readonly keys?: IntentKeys;
}

interface Transition {
  /** O processo como a lista o mostra; a revisão dele é a que a mudança confere (`If-Match`). */
  readonly process: ProcessSummary;
  readonly change: (
    api: ProcessApi,
    on: {
      readonly workspaceId: string;
      readonly processId: string;
      readonly revision: number;
      readonly idempotencyKey: string;
    },
  ) => Promise<ApiResult<ProcessSummary>>;
  /** O nome da mudança e o que ela manda, que entram na chave junto do alvo. */
  readonly intent: readonly unknown[];
}

/**
 * As ações do seletor de processos sobre o serviço. Cada ação devolve o motivo da recusa em PT-BR (o diálogo o mostra)
 * ou `null`; as que não têm diálogo mostram a recusa como aviso da página.
 *
 * NOTE: criar abre o processo novo, então `guardedCreate` espera a confirmação da troca quando o rascunho aberto tem
 * alteração não salva. Sem confirmação a esperar, a recusa volta ao diálogo; depois de uma confirmação, o diálogo já
 * fechou e ela vira aviso.
 */
export function createCatalogActions(
  params: CatalogActionsParams,
): CatalogActions {
  const { workspace, newDocument, keys = createIntentKeys() } = params;
  const { active, live, archived, opened, catalog } = workspace;
  const { openProcess, requestGuarded, showNotice, remount } = workspace;
  const { source, refresh } = catalog;
  const activeId = active?.id;

  interface Creation {
    readonly name: string;
    readonly document: ProcessDocumentPayload;
    readonly onCreated?: (processId: string) => void;
  }

  async function create({
    name,
    document,
    onCreated,
  }: Creation): Promise<ActionRefusal> {
    if (source === null) {
      return null;
    }
    const creation = {
      workspaceId: source.workspaceId,
      name,
      document,
    };
    const created = await source.api.createProcess({
      ...creation,
      idempotencyKey: keys.current(['create', creation]),
    });
    if (!created.ok) {
      return processErrorMessage(created.error);
    }
    keys.renew();
    await refresh();
    onCreated?.(created.value.id);
    openProcess(created.value.id);
    return null;
  }

  async function transit(request: Transition): Promise<ActionRefusal> {
    if (source === null) {
      return null;
    }
    const { api, workspaceId } = source;
    const { process } = request;
    const target = {
      workspaceId,
      processId: process.id,
      revision: process.revision,
    };
    const changed = await request.change(api, {
      ...target,
      idempotencyKey: keys.current([...request.intent, target]),
    });
    if (!changed.ok) {
      return processErrorMessage(changed.error);
    }
    keys.renew();
    await refresh();
    return null;
  }

  async function changeActive(change: {
    readonly name?: string;
    readonly description?: string;
  }): Promise<ActionRefusal> {
    if (active === undefined) {
      return null;
    }
    return transit({
      process: active,
      intent: ['change', change],
      change: (api, on) => api.changeProcess({ ...on, ...change }),
    });
  }

  function reportRefusal(refusal: ActionRefusal) {
    if (refusal !== null) {
      showNotice(refusal);
    }
  }

  function guardedCreate(creation: Creation): Promise<ActionRefusal> {
    let immediate = true;
    let started: Promise<ActionRefusal> | null = null;
    requestGuarded(() => {
      if (immediate) {
        started = create(creation);
      } else {
        void create(creation).then(reportRefusal);
      }
    });
    immediate = false;
    return started ?? Promise.resolve(null);
  }

  function duplicate() {
    if (source === null || activeId === undefined) {
      return;
    }
    const { api, workspaceId } = source;
    const target = { workspaceId, processId: activeId };
    requestGuarded(() => {
      void api
        .duplicateProcess({
          ...target,
          idempotencyKey: keys.current(['duplicate', target]),
        })
        .then(async (result) => {
          if (!result.ok) {
            showNotice(processErrorMessage(result.error));
            return;
          }
          keys.renew();
          await refresh();
          openProcess(result.value.id);
        });
    });
  }

  function archive() {
    if (active === undefined) {
      return;
    }
    const neighbor = neighborDefinition({ live, definitionId: active.id });
    requestGuarded(() => {
      void transit({
        process: active,
        intent: ['archive'],
        change: (api, on) => api.archiveProcess(on),
      }).then((refusal) => {
        reportRefusal(refusal);
        if (refusal === null && neighbor !== undefined) {
          openProcess(neighbor.id);
        }
      });
    });
  }

  function restore(processId: string) {
    const process = archived.find((item) => item.id === processId);
    if (process === undefined) {
      return;
    }
    void transit({
      process,
      intent: ['restore'],
      change: (api, on) => api.restoreProcess(on),
    }).then(reportRefusal);
  }

  function openVersion(version: number) {
    if (source === null || activeId === undefined || opened.kind !== 'ready') {
      return;
    }
    const { api, workspaceId } = source;
    const { store } = opened;
    void api
      .readVersion({ workspaceId, processId: activeId, version })
      .then(async (read) => {
        if (!read.ok) {
          showNotice(processErrorMessage(read.error));
          return;
        }
        try {
          await store.save(textOfPayload(read.value.document));
          remount();
        } catch (error) {
          showNotice(
            error instanceof Error
              ? error.message
              : 'O rascunho não pôde ser substituído.',
          );
        }
      });
  }

  return {
    create: (name) => guardedCreate({ name, document: newDocument }),
    createDescribed: ({ name, onCreated }) =>
      guardedCreate({ name, document: DESCRIBED_DOCUMENT, onCreated }),
    rename: (name) => changeActive({ name }),
    describe: (description) => changeActive({ description }),
    duplicate,
    archive,
    restore,
    openVersion,
  };
}
