import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

import type { ProcessApi } from '@/shared/api/process-api';
import type { ProcessSummary } from '@/shared/api/process-contract';

import type { DraftConflict } from './api-draft-store';
import { loadOpenedProcess, type OpenedProcess } from './load-opened-process';
import type { LatestVersion } from './publication';

export interface UseOpenedProcessParams {
  readonly source: {
    readonly api: ProcessApi;
    readonly workspaceId: string;
  } | null;
  /** O processo aberto; `undefined` sem nenhum. */
  readonly active: ProcessSummary | undefined;
  /** Os processos em uso, de onde saem os que um subprocesso pode chamar. */
  readonly live: readonly ProcessSummary[];
  /** Muda quando o editor precisa abrir de novo o mesmo processo, com o que está gravado. */
  readonly generation: number;
  readonly onConflict: (conflict: DraftConflict | null) => void;
  /** Uma revisão nova do rascunho foi gravada. */
  readonly onSaved: () => void;
}

export interface OpenedProcessAccess {
  readonly opened: OpenedProcess;
  /** Lê de novo, depois de uma abertura que falhou. */
  readonly retry: () => void;
  /** A versão que acabou de ser publicada passa a ser a última do processo aberto. */
  readonly markPublished: (latest: LatestVersion) => void;
}

const NONE: OpenedProcess = { kind: 'none' };
const LOADING: OpenedProcess = { kind: 'loading' };

/**
 * O processo aberto no editor: o rascunho, a última versão e os processos chamáveis, lidos do serviço quando o processo
 * ou a geração muda. A abertura não recomeça quando só o catálogo é relido, para o editor não perder a edição: o que
 * vem do catálogo é lido no momento de abrir, e não a cada renderização.
 */
export function useOpenedProcess(
  params: UseOpenedProcessParams,
): OpenedProcessAccess {
  const { source, active, generation } = params;
  const activeId = active?.id;
  const [opened, setOpened] = useState<OpenedProcess>(NONE);
  const [attempt, setAttempt] = useState(0);
  const latestParams = useRef(params);
  useEffect(() => {
    latestParams.current = params;
  });

  const opening = useMemo(
    () => ({ source, activeId, generation, attempt }),
    [source, activeId, generation, attempt],
  );

  useEffect(() => {
    const { source: from, activeId: openId } = opening;
    const { active: process, live, onConflict, onSaved } = latestParams.current;
    if (from === null || process === undefined || openId === undefined) {
      setOpened(NONE);
      return;
    }
    let cancelled = false;
    setOpened(LOADING);
    void loadOpenedProcess({
      ...from,
      process,
      others: live,
      onConflict,
      onSaved,
    }).then((result) => {
      if (!cancelled) {
        setOpened(result);
      }
    });
    return () => {
      cancelled = true;
    };
  }, [opening]);

  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  const markPublished = useCallback((latest: LatestVersion) => {
    setOpened((previous) =>
      previous.kind === 'ready' ? { ...previous, latest } : previous,
    );
  }, []);
  return { opened, retry, markPublished };
}
