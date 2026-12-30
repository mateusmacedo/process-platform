import { useCallback, useEffect, useState } from 'react';
import type { ApiResult } from '@/shared/api/api-result';
import { processErrorMessage } from '@/shared/api/process-errors';
import type {
  SampleContent,
  SampleSetData,
  SampleSetSummary,
} from '@/shared/api/sample-set-contract';
import {
  createIntentKeys,
  type IntentKeys,
} from '@/shared/hooks/use-intent-key';
import { createSample, removeSample, updateSample } from './sample-set-actions';

export interface SampleSetWrite extends SampleContent {
  readonly name: string;
  readonly idempotencyKey: string;
}

export interface SampleSetTarget {
  readonly sampleSetId: string;
  readonly revision: number;
  readonly idempotencyKey: string;
}

/** Os conjuntos de exemplo do processo aberto; o editor não sabe de rota, espaço nem processo. */
export interface SampleSetService {
  readonly list: () => Promise<ApiResult<readonly SampleSetSummary[]>>;
  readonly read: (sampleSetId: string) => Promise<ApiResult<SampleSetData>>;
  readonly create: (
    write: SampleSetWrite,
  ) => Promise<ApiResult<SampleSetSummary>>;
  readonly change: (
    write: SampleSetWrite & SampleSetTarget,
  ) => Promise<ApiResult<SampleSetSummary>>;
  readonly remove: (target: SampleSetTarget) => Promise<ApiResult<void>>;
}

export type SampleListing =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly items: readonly SampleSetSummary[] };

export interface SampleSets {
  readonly listing: SampleListing;
  readonly selected: SampleSetSummary | undefined;
  readonly select: (sampleSetId: string) => void;
  readonly busy: boolean;
  /** Por que a última ação não foi feita. */
  readonly problem: string | null;
  /** O que a última ação fez, para anunciar. */
  readonly notice: string;
  readonly reload: () => void;
  readonly load: () => Promise<SampleSetData | null>;
  /** Devolve se o conjunto foi guardado. */
  readonly create: (name: string, content: SampleContent) => Promise<boolean>;
  readonly update: (content: SampleContent) => Promise<void>;
  readonly remove: () => Promise<void>;
}

const LOADING: SampleListing = { kind: 'loading' };

/** WHY: o conjunto mudou em outro lugar; sem reler, a revisão da tela continuaria velha a cada nova tentativa. */
const PRECONDITION_FAILED = 412;

const CHANGED_ELSEWHERE =
  'Este conjunto de exemplo mudou em outro lugar depois que você o abriu.';

/** NOTE: se a releitura falhar, quem conta é a falha da lista, e o texto não diz que ela foi relida. */
function changedMessage(reread: boolean): string {
  return reread
    ? `${CHANGED_ELSEWHERE} A lista foi relida: confira e tente de novo.`
    : CHANGED_ELSEWHERE;
}

/** O que as ações sobre os conjuntos usam do estado da lista. */
export interface SampleSetContext {
  readonly service: SampleSetService;
  readonly selected: SampleSetSummary | undefined;
  readonly keys: IntentKeys;
  readonly run: <T>(
    request: () => Promise<ApiResult<T>>,
  ) => Promise<{ readonly value: T } | null>;
  readonly keep: (saved: SampleSetSummary) => void;
  readonly drop: (sampleSetId: string) => void;
  readonly announce: (notice: string) => void;
}

function useSampleListing(service: SampleSetService) {
  const [listing, setListing] = useState<SampleListing>(LOADING);

  const reread = useCallback(async () => {
    const result = await service.list();
    setListing(
      result.ok
        ? { kind: 'ready', items: result.value }
        : { kind: 'failed', message: processErrorMessage(result.error) },
    );
    return result.ok;
  }, [service]);

  const reload = useCallback(async () => {
    setListing(LOADING);
    await reread();
  }, [reread]);

  useEffect(() => {
    void reload();
  }, [reload]);

  return { listing, setListing, reread, reload };
}

export function useSampleSets(service: SampleSetService): SampleSets {
  const { listing, setListing, reread, reload } = useSampleListing(service);
  const [selectedId, setSelectedId] = useState('');
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);
  const [notice, setNotice] = useState('');
  const [keys] = useState(createIntentKeys);

  const items = listing.kind === 'ready' ? listing.items : [];
  const selected = items.find((item) => item.sampleSetId === selectedId);

  async function run<T>(request: () => Promise<ApiResult<T>>) {
    setBusy(true);
    setProblem(null);
    setNotice('');
    const result = await request();
    if (result.ok) {
      setBusy(false);
      return { value: result.value };
    }
    setProblem(
      result.error.status === PRECONDITION_FAILED
        ? changedMessage(await reread())
        : processErrorMessage(result.error),
    );
    setBusy(false);
    return null;
  }

  function keep(saved: SampleSetSummary) {
    const others = items.filter(
      (item) => item.sampleSetId !== saved.sampleSetId,
    );
    setListing({ kind: 'ready', items: [...others, saved] });
    setSelectedId(saved.sampleSetId);
    keys.renew();
  }

  function drop(sampleSetId: string) {
    const others = items.filter((item) => item.sampleSetId !== sampleSetId);
    setListing({ kind: 'ready', items: others });
    setSelectedId('');
    keys.renew();
  }

  const context: SampleSetContext = {
    service,
    selected,
    keys,
    run,
    keep,
    drop,
    announce: setNotice,
  };

  return {
    listing,
    selected,
    select: (sampleSetId) => {
      setSelectedId(sampleSetId);
      setProblem(null);
      setNotice('');
    },
    busy,
    problem,
    notice,
    reload: () => {
      void reload();
    },
    load: async () => {
      if (selected === undefined) {
        return null;
      }
      const read = await run(() => service.read(selected.sampleSetId));
      return read === null ? null : read.value;
    },
    create: (name, content) => createSample({ context, name, content }),
    update: (content) => updateSample({ context, content }),
    remove: () => removeSample(context),
  };
}
