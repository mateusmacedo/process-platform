import {
  type RefObject,
  useCallback,
  useEffect,
  useEffectEvent,
  useRef,
  useState,
} from 'react';
import type { ProcessSummary } from '@/shared/api/process-contract';
import { useReloadOnFocus } from '@/shared/hooks/use-reload-on-focus';
import {
  type ProcessCatalogAccess,
  useProcessCatalog,
} from '@/shared/process/use-process-catalog';

import type { ActiveProcessStore } from './active-process-store';
import type { DraftConflict } from './api-draft-store';
import type { OpenedProcess } from './load-opened-process';
import { openDefinition, resolveAddressRequest } from './open-process';
import { readRequestedProcess, writeProcessAddress } from './process-address';
import type { EditorGuard } from './process-editor';
import type { LatestVersion } from './publication';
import { useOpenedProcess } from './use-opened-process';

export interface UseProcessWorkspaceParams {
  readonly activeStore: ActiveProcessStore;
}

interface PendingAction {
  readonly run: () => void;
}

export interface ProcessWorkspace {
  readonly catalog: ProcessCatalogAccess;
  /** O catálogo foi lido e o processo aberto foi escolhido. */
  readonly ready: boolean;
  readonly active: ProcessSummary | undefined;
  /** Processos em uso, na ordem do serviço. */
  readonly live: readonly ProcessSummary[];
  readonly archived: readonly ProcessSummary[];
  /** O rascunho, a última versão e os processos chamáveis do processo aberto. */
  readonly opened: OpenedProcess;
  readonly retryOpen: () => void;
  readonly markPublished: (latest: LatestVersion) => void;
  readonly notice: string | null;
  /** Muda quando o editor precisa remontar sem trocar de processo (rascunho substituído por uma versão). */
  readonly generation: number;
  readonly guardRef: RefObject<EditorGuard | null>;
  /**
   * Há uma troca esperando a confirmação, porque o rascunho aberto tem alteração não salva. No conflito a confirmação
   * sai da frente, para a escolha do conflito ficar ao alcance; o "salvar e trocar" termina depois da escolha.
   */
  readonly confirmingSwitch: boolean;
  /** A gravação do rascunho espera a escolha, porque ele mudou em outro lugar. */
  readonly conflict: DraftConflict | null;
  readonly showNotice: (message: string) => void;
  readonly dismissNotice: () => void;
  readonly remount: () => void;
  readonly openProcess: (definitionId: string) => void;
  /** Roda `run` agora ou, com alteração não salva no editor, depois da confirmação. */
  readonly requestGuarded: (run: () => void) => void;
  readonly requestOpen: (definitionId: string) => void;
  readonly saveAndSwitch: () => Promise<void>;
  readonly switchWithoutSaving: () => void;
  readonly cancelSwitch: () => void;
  /** Recarrega o que está gravado e reabre o editor, descartando o que a tela tinha e não gravou. */
  readonly reloadFromServer: () => Promise<void>;
  /** No conflito, grava a versão desta tela por cima da que foi gravada em outro lugar. */
  readonly keepMine: () => Promise<void>;
}

interface KeepOpenParams {
  readonly ready: boolean;
  readonly activeId: string | null;
  readonly active: ProcessSummary | undefined;
  readonly live: readonly ProcessSummary[];
  readonly onOpen: (definitionId: string | null) => void;
}

/** O processo aberto que saiu da lista (arquivado em outro lugar) cede o lugar ao primeiro da lista. */
function useKeepOpen(params: KeepOpenParams): void {
  const { ready, activeId, active, live, onOpen } = params;
  useEffect(() => {
    if (!ready || (activeId !== null && active !== undefined)) {
      return;
    }
    const next = openDefinition({ live, candidates: [] });
    if ((next?.id ?? null) !== activeId) {
      onOpen(next?.id ?? null);
    }
  }, [ready, activeId, active, live, onOpen]);
}

interface ReopenParams {
  /** A revisão do rascunho que o catálogo mostra; muda quando o serviço grava uma revisão nova. */
  readonly revisionId: string | undefined;
  readonly opened: OpenedProcess;
  readonly guardRef: RefObject<EditorGuard | null>;
  readonly onReopen: () => void;
}

/**
 * O desenho gravado em outro lugar reabre o editor, desde que não haja alteração não salva nesta tela. A conferência
 * só acontece quando o catálogo mostra uma revisão nova, e a gravação desta tela dá a mesma revisão que o editor tem.
 */
function useReopenOnExternalDraft(params: ReopenParams): void {
  const { revisionId, opened, guardRef, onReopen } = params;
  const reopenIfChanged = useEffectEvent((shown: string) => {
    const unsaved = guardRef.current?.hasChanges === true;
    if (
      opened.kind === 'ready' &&
      !unsaved &&
      shown !== opened.store.revisionId()
    ) {
      onReopen();
    }
  });
  useEffect(() => {
    if (revisionId !== undefined) {
      reopenIfChanged(revisionId);
    }
  }, [revisionId]);
}

/**
 * Estado da página de processos: o catálogo do espaço, o processo aberto (pelo endereço, pelo último aberto nesta aba
 * ou pelo primeiro) e a confirmação das trocas quando o rascunho aberto tem alteração não salva.
 */
export function useProcessWorkspace(
  params: UseProcessWorkspaceParams,
): ProcessWorkspace {
  const { activeStore } = params;
  const catalog = useProcessCatalog({ scope: 'all' });
  const { processes: live, archived, loaded, source, refresh } = catalog;
  const [ready, setReady] = useState(false);
  const [activeId, setActiveId] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [generation, setGeneration] = useState(0);
  const [pending, setPending] = useState<PendingAction | null>(null);
  const [conflict, setConflict] = useState<DraftConflict | null>(null);
  const guardRef = useRef<EditorGuard>(null);

  const active =
    activeId === null ? undefined : live.find((item) => item.id === activeId);
  const { opened, retry, markPublished } = useOpenedProcess({
    source,
    active,
    live,
    generation,
    onConflict: setConflict,
    onSaved: () => {
      void refresh();
    },
  });

  const openFirst = useEffectEvent(() => {
    const address = resolveAddressRequest({
      live,
      archived,
      requestedId: readRequestedProcess(),
    });
    const first = openDefinition({
      live,
      candidates: [address.definitionId, activeStore.load()],
    });
    setActiveId(first?.id ?? null);
    setNotice(address.notice ?? null);
    setReady(true);
  });

  useEffect(() => {
    if (loaded && !ready) {
      openFirst();
    }
  }, [loaded, ready]);

  useEffect(() => {
    if (activeId === null) {
      return;
    }
    activeStore.save(activeId);
    writeProcessAddress(activeId);
  }, [activeId, activeStore]);

  useKeepOpen({ ready, activeId, active, live, onOpen: setActiveId });
  useReopenOnExternalDraft({
    revisionId: active?.draftRevision.id,
    opened,
    guardRef,
    onReopen: () => setGeneration((value) => value + 1),
  });

  useReloadOnFocus({
    reload: () => {
      void refresh();
    },
    enabled: ready,
  });

  const openProcess = useCallback((definitionId: string) => {
    setActiveId(definitionId);
    setNotice(null);
  }, []);

  const requestGuarded = useCallback((run: () => void) => {
    if (guardRef.current?.hasChanges) {
      setPending({ run });
      return;
    }
    run();
  }, []);

  function requestOpen(definitionId: string) {
    if (definitionId === activeId) {
      return;
    }
    requestGuarded(() => openProcess(definitionId));
  }

  async function saveAndSwitch() {
    const saved = (await guardRef.current?.save()) ?? true;
    setPending(null);
    if (saved) {
      pending?.run();
    }
  }

  function switchWithoutSaving() {
    setPending(null);
    pending?.run();
  }

  async function reloadFromServer() {
    if (opened.kind === 'ready') {
      opened.store.discard();
    }
    await refresh();
    setGeneration((value) => value + 1);
  }

  async function keepMine() {
    if (opened.kind !== 'ready') {
      return;
    }
    const kept = await opened.store.keepMine();
    if (!kept) {
      setNotice('A sua versão não pôde ser gravada. Tente de novo.');
    }
  }

  return {
    catalog,
    ready,
    active,
    live,
    archived,
    opened,
    retryOpen: retry,
    markPublished,
    notice,
    generation,
    guardRef,
    confirmingSwitch: pending !== null && conflict === null,
    conflict,
    showNotice: setNotice,
    dismissNotice: () => setNotice(null),
    remount: () => setGeneration((value) => value + 1),
    openProcess,
    requestGuarded,
    requestOpen,
    saveAndSwitch,
    switchWithoutSaving,
    cancelSwitch: () => setPending(null),
    reloadFromServer,
    keepMine,
  };
}
