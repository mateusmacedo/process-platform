import { describe, expect, it } from 'vitest';
import type { ApiError } from '@/shared/api/api-result';
import { confirmRefusalOf } from './confirm-refusal';

describe('confirmRefusalOf', () => {
  it('trata a análise vencida pelo código do problema', () => {
    const error: ApiError = {
      kind: 'unexpected',
      status: 409,
      message: 'x',
      problem: {
        type: 'migration_analysis_stale',
        title: 'vencida',
        status: 409,
      },
    };

    expect(confirmRefusalOf(error).kind).toBe('stale');
  });

  it('trata a execução que não migra com o título do problema', () => {
    const error: ApiError = {
      kind: 'unexpected',
      status: 409,
      message: 'x',
      problem: {
        type: 'run_not_migratable',
        title: 'Há execuções que não migram.',
        status: 409,
      },
    };

    expect(confirmRefusalOf(error)).toEqual({
      kind: 'not-migratable',
      text: 'Há execuções que não migram.',
    });
  });

  it('trata o acesso negado com a mensagem de permissão', () => {
    const error: ApiError = {
      kind: 'unexpected',
      status: 403,
      message: 'x',
    };

    expect(confirmRefusalOf(error).kind).toBe('forbidden');
  });
});
