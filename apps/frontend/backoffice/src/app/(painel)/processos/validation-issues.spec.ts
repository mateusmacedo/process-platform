import type {
  ValidationIssue,
  ValidationResult,
} from '@/shared/api/process-contract';

import { issuesAt, processErrorCount } from './validation-issues';

function issue(overrides: Partial<ValidationIssue>): ValidationIssue {
  return {
    key: 'unreachable:a',
    code: 'unreachable',
    severity: 'error',
    message: 'A etapa não é alcançada.',
    ...overrides,
  };
}

const RESULT: ValidationResult = {
  issues: [
    issue({ nodeId: 'a' }),
    issue({ key: 'invalid-edge:e-1', edgeId: 'e-1', severity: 'warning' }),
    issue({ key: 'unnamed-lane:l-1', laneId: 'l-1' }),
  ],
  levels: [
    { path: ['sub'], issues: [issue({ key: 'missing-start' })] },
    {
      path: ['sub', 'inner'],
      issues: [issue({ key: 'no-exit:x', nodeId: 'x' })],
    },
  ],
};

describe('issuesAt', () => {
  it('devolve os problemas do desenho principal quando o caminho é vazio', () => {
    expect(issuesAt({ result: RESULT, path: [] })).toEqual([
      {
        key: 'unreachable:a',
        message: 'A etapa não é alcançada.',
        severity: 'error',
        nodeId: 'a',
        edgeId: undefined,
      },
      {
        key: 'invalid-edge:e-1',
        message: 'A etapa não é alcançada.',
        severity: 'warning',
        nodeId: undefined,
        edgeId: 'e-1',
      },
      {
        key: 'unnamed-lane:l-1',
        message: 'A etapa não é alcançada.',
        severity: 'error',
        nodeId: undefined,
        edgeId: undefined,
      },
    ]);
  });

  it('devolve os do subprocesso que o caminho aponta, e só os dele', () => {
    expect(
      issuesAt({ result: RESULT, path: ['sub'] }).map((item) => item.key),
    ).toEqual(['missing-start']);
    expect(
      issuesAt({ result: RESULT, path: ['sub', 'inner'] }).map(
        (item) => item.key,
      ),
    ).toEqual(['no-exit:x']);
  });

  it('não devolve nada para o subprocesso que o serviço não citou', () => {
    expect(issuesAt({ result: RESULT, path: ['outro'] })).toEqual([]);
    expect(issuesAt({ result: RESULT, path: ['inner'] })).toEqual([]);
  });
});

describe('processErrorCount', () => {
  it('conta só os erros do desenho principal, sem os avisos nem os de dentro dos subprocessos', () => {
    expect(processErrorCount(RESULT)).toBe(2);
    expect(processErrorCount({ issues: [], levels: RESULT.levels })).toBe(0);
  });
});
