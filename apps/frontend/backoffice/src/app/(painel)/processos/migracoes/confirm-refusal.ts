import type { ApiError } from '@/shared/api/api-result';
import { migrationErrorText } from './analysis-step-messages';

export type ConfirmRefusalKind =
  | 'stale'
  | 'not-migratable'
  | 'forbidden'
  | 'rejected'
  | 'other';

export interface ConfirmRefusal {
  readonly kind: ConfirmRefusalKind;
  readonly text: string;
}

const STALE_STATUS = 409;
const STALE_CODE = 'migration_analysis_stale';
const NOT_MIGRATABLE_CODE = 'run_not_migratable';
const FORBIDDEN_STATUS = 403;
const REJECTED_STATUSES: ReadonlySet<number> = new Set([412, 422]);

const STALE_TEXT =
  'A análise ficou vencida. Reanalise antes de confirmar a migração.';

/** WHY: `409` aparece para dois motivos diferentes; o código do problema diz qual, e a tela trata cada um. */
export function confirmRefusalOf(error: ApiError): ConfirmRefusal {
  const code = error.problem?.type;
  if (error.status === STALE_STATUS && code === STALE_CODE) {
    return { kind: 'stale', text: STALE_TEXT };
  }
  if (error.status === STALE_STATUS && code === NOT_MIGRATABLE_CODE) {
    return {
      kind: 'not-migratable',
      text: error.problem?.title ?? error.message,
    };
  }
  if (error.status === FORBIDDEN_STATUS) {
    return { kind: 'forbidden', text: migrationErrorText(error) };
  }
  if (error.status !== undefined && REJECTED_STATUSES.has(error.status)) {
    return { kind: 'rejected', text: error.problem?.title ?? error.message };
  }
  return { kind: 'other', text: migrationErrorText(error) };
}
