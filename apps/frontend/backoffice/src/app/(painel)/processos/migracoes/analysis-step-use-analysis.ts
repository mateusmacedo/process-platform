import { useEffect, useRef, useState } from 'react';
import type { ApiError, ApiResult } from '@/shared/api/api-result';
import type { MigrationApi } from '@/shared/api/migration-api';
import type {
  MigrationAnalysis,
  MigrationPlan,
} from '@/shared/api/migration-contract';

/** WHY: a análise do `run` é curta; uma espera a cada 2 s basta e dispensa tempo real. */
export const ANALYSIS_POLL_INTERVAL_MS = 2000;
export const ANALYSIS_TIMEOUT_MS = 60_000;

export type AnalysisPhase =
  | 'idle'
  | 'requesting'
  | 'polling'
  | 'ready'
  | 'timed-out'
  | 'failed'
  | 'analysis-failed';

export interface AnalysisState {
  readonly phase: AnalysisPhase;
  readonly analysis: MigrationAnalysis | null;
  readonly error: ApiError | null;
}

export interface UseAnalysisParams {
  readonly workspaceId: string;
  readonly plan: MigrationPlan;
  readonly api: MigrationApi;
}

export interface UseAnalysis extends AnalysisState {
  /** Pede uma análise nova, com chave de idempotência nova. */
  readonly analyse: () => void;
  /** Repete o pedido que falhou ou expirou, com a mesma chave. */
  readonly retry: () => void;
}

const INITIAL_STATE: AnalysisState = {
  phase: 'idle',
  analysis: null,
  error: null,
};

function failedState(error: ApiError): AnalysisState {
  return { phase: 'failed', analysis: null, error };
}

function newKey(): string {
  return crypto.randomUUID();
}

/** O pedido da análise e a espera pelo fim dela, com tempo limite e cancelamento ao desmontar. */
export function useAnalysis(params: UseAnalysisParams): UseAnalysis {
  const { workspaceId, plan, api } = params;
  const [state, setState] = useState<AnalysisState>(INITIAL_STATE);
  const keyRef = useRef<string | null>(null);
  const runRef = useRef(0);
  const timerRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    return () => {
      runRef.current += 1;
      clearTimer(timerRef);
    };
  }, []);

  function start(reuseKey: boolean): void {
    if (!reuseKey || keyRef.current === null) {
      keyRef.current = newKey();
    }
    const run = beginRun(runRef, timerRef);
    setState({ phase: 'requesting', analysis: null, error: null });
    void requestAnalysis({
      api,
      workspaceId,
      planId: plan.id,
      run,
      runRef,
      keyRef,
      setState,
      timerRef,
    });
  }

  return {
    ...state,
    analyse: () => start(false),
    retry: () => start(true),
  };
}

interface RequestParams {
  readonly api: MigrationApi;
  readonly workspaceId: string;
  readonly planId: string;
  readonly run: number;
  readonly runRef: { current: number };
  readonly keyRef: { current: string | null };
  readonly setState: (state: AnalysisState) => void;
  readonly timerRef: { current: ReturnType<typeof setTimeout> | null };
}

async function requestAnalysis(params: RequestParams): Promise<void> {
  const { api, workspaceId, planId, run, runRef, keyRef, setState } = params;
  const result = await api.requestAnalysis({
    workspaceId,
    planId,
    idempotencyKey: keyRef.current ?? newKey(),
  });
  if (runRef.current !== run) {
    return;
  }
  if (!result.ok) {
    setState(failedState(result.error));
    return;
  }
  settle({ ...params, result, startedAt: Date.now() });
}

interface SettleParams extends RequestParams {
  readonly result: ApiResult<MigrationAnalysis>;
  readonly startedAt: number;
}

function settle(params: SettleParams): void {
  const { result, run, runRef, setState, startedAt } = params;
  if (!result.ok) {
    setState(failedState(result.error));
    return;
  }
  const analysis = result.value;
  if (analysis.status === 'DONE') {
    setState({ phase: 'ready', analysis, error: null });
    return;
  }
  if (analysis.status === 'FAILED') {
    setState({ phase: 'analysis-failed', analysis, error: null });
    return;
  }
  setState({ phase: 'polling', analysis, error: null });
  scheduleView({ ...params, analysisId: analysis.id, startedAt, run, runRef });
}

interface ScheduleParams extends RequestParams {
  readonly analysisId: string;
  readonly startedAt: number;
}

function scheduleView(params: ScheduleParams): void {
  const { timerRef, run, runRef } = params;
  timerRef.current = setTimeout(() => {
    timerRef.current = null;
    if (runRef.current !== run) {
      return;
    }
    void viewAnalysis(params);
  }, ANALYSIS_POLL_INTERVAL_MS);
}

async function viewAnalysis(params: ScheduleParams): Promise<void> {
  const { api, workspaceId, planId, analysisId, run, runRef, setState } =
    params;
  const result = await api.viewAnalysis({ workspaceId, planId, analysisId });
  if (runRef.current !== run) {
    return;
  }
  if (!result.ok) {
    setState(failedState(result.error));
    return;
  }
  if (result.value.status === 'DONE') {
    setState({ phase: 'ready', analysis: result.value, error: null });
    return;
  }
  if (result.value.status === 'FAILED') {
    setState({ phase: 'analysis-failed', analysis: result.value, error: null });
    return;
  }
  if (Date.now() - params.startedAt >= ANALYSIS_TIMEOUT_MS) {
    setState({ phase: 'timed-out', analysis: null, error: null });
    return;
  }
  scheduleView(params);
}

function beginRun(
  runRef: { current: number },
  timerRef: { current: ReturnType<typeof setTimeout> | null },
): number {
  clearTimer(timerRef);
  runRef.current += 1;
  return runRef.current;
}

function clearTimer(timerRef: {
  current: ReturnType<typeof setTimeout> | null;
}): void {
  if (timerRef.current !== null) {
    clearTimeout(timerRef.current);
    timerRef.current = null;
  }
}
