import { isRecord } from '@/shared/process/stored-values';
import type { Page } from './board-contract';
import { toPage } from './board-contract-readers';

/**
 * O resultado de uma ação numa execução. `outcome` vem como `APPLIED`, `IGNORED`, `SKIPPED` ou `FAILED`, e `reason` traz
 * o motivo em texto quando a ação não aplicou o efeito.
 */
export interface AutomationActionResultData {
  readonly position: number;
  readonly kind: string;
  readonly outcome: string;
  readonly reason: string | null;
}

/**
 * Uma execução do histórico da automação. `status` vem como `RAN`, `SKIPPED` ou `FAILED`; quando não rodou, `reason`
 * diz por quê (como `automation_chain_limit`).
 */
export interface AutomationExecutionData {
  readonly eventId: string;
  readonly eventType: string;
  readonly depth: number;
  readonly at: string;
  readonly status: string;
  readonly reason: string | null;
  readonly detail: string | null;
  readonly actions: readonly AutomationActionResultData[];
}

function nullableText(value: unknown): string | null {
  return typeof value === 'string' ? value : null;
}

function toActionResult(item: unknown): AutomationActionResultData | null {
  if (
    !isRecord(item) ||
    typeof item.position !== 'number' ||
    typeof item.kind !== 'string' ||
    typeof item.outcome !== 'string'
  ) {
    return null;
  }
  return {
    position: item.position,
    kind: item.kind,
    outcome: item.outcome,
    reason: nullableText(item.reason),
  };
}

function toActionResults(value: unknown): AutomationActionResultData[] | null {
  if (!Array.isArray(value)) {
    return null;
  }
  const results: AutomationActionResultData[] = [];
  for (const item of value) {
    const result = toActionResult(item);
    if (result === null) {
      return null;
    }
    results.push(result);
  }
  return results;
}

/** Lê uma execução do histórico; `null` quando o corpo não tem a forma do contrato. */
export function toExecution(body: unknown): AutomationExecutionData | null {
  if (
    !isRecord(body) ||
    typeof body.eventId !== 'string' ||
    typeof body.eventType !== 'string' ||
    typeof body.depth !== 'number' ||
    typeof body.at !== 'string' ||
    typeof body.status !== 'string'
  ) {
    return null;
  }
  const actions = toActionResults(body.actions ?? []);
  if (actions === null) {
    return null;
  }
  return {
    eventId: body.eventId,
    eventType: body.eventType,
    depth: body.depth,
    at: body.at,
    status: body.status,
    reason: nullableText(body.reason),
    detail: nullableText(body.detail),
    actions,
  };
}

/** Lê uma página do histórico de execuções; `null` quando algum item não tem a forma do contrato. */
export function toExecutionPage(
  body: unknown,
): Page<AutomationExecutionData> | null {
  return toPage({ value: body, read: toExecution });
}
