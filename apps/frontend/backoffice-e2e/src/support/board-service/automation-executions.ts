import type {
  AutomationActionResultRecord,
  AutomationExecutionRecord,
} from './records';

/** O instante das execuções semeadas: os testes do histórico leem a data que a tela mostra, e ela não muda entre rodadas. */
export const AUTOMATION_EXECUTION_TIME = '2026-12-17T12:00:00.000Z';

export interface AutomationExecutionSeed {
  readonly eventId: string;
  readonly status: string;
  readonly eventType?: string;
  readonly at?: string;
  readonly reason?: string | null;
  readonly actions?: readonly AutomationActionResultRecord[];
}

/** Uma execução do histórico como o `board` a devolve; sem ações, a situação e o motivo dizem o que aconteceu. */
export function automationExecutionSeed({
  eventId,
  status,
  eventType = 'card.moved',
  at = AUTOMATION_EXECUTION_TIME,
  reason = null,
  actions = [],
}: AutomationExecutionSeed): AutomationExecutionRecord {
  return {
    eventId,
    eventType,
    depth: 1,
    at,
    status,
    reason,
    detail: null,
    actions,
  };
}

/** O resultado de uma ação numa execução, pela posição dela na automação. */
export function actionResultSeed(
  position: number,
  kind: string,
  outcome: string,
  reason: string | null = null,
): AutomationActionResultRecord {
  return { position, kind, outcome, reason };
}
