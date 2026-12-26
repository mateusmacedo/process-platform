import type {
  ValidationIssue,
  ValidationResult,
} from '@/shared/api/process-contract';

import {
  COLLABORATION_TAB,
  openingTab,
} from './definitions/definitions-opening';
import { SHOP_COLLABORATION } from './model/collaboration-test-kit';
import { EMPTY_DECLARATIONS } from './model/declarations';
import { isDeclarationIssue } from './model/issues';
import { blockIssue, itemIssue } from './properties/expression-input';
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

describe('problemas da colaboração', () => {
  const declarations = {
    ...EMPTY_DECLARATIONS,
    collaboration: SHOP_COLLABORATION,
  };

  function shown(overrides: Partial<ValidationIssue>) {
    const result = { issues: [issue(overrides)], levels: [] };
    return issuesAt({ result, path: [] });
  }

  it.each([
    [
      'duplicate-declaration-id',
      'p-loja',
      undefined,
      'O id "p-loja" é usado por mais de uma definição.',
    ],
    [
      'participant-self-repeated',
      'p-fornecedor',
      undefined,
      'O participante "Fornecedor" repete o próprio processo, que só pode ser um participante.',
    ],
    [
      'pool-outline-repeated',
      'p-fornecedor',
      undefined,
      'O Pool do participante "Fornecedor" está sem contorno, e só um Pool pode ficar assim.',
    ],
    [
      'participant-process-unknown',
      'p-fornecedor',
      undefined,
      'O participante "Fornecedor" usa a versão 2 do processo "Vender", que não existe neste espaço de trabalho.',
    ],
    [
      'partner-unknown',
      'p-fornecedor',
      'partnerEntityRefs',
      'O participante "Fornecedor" cita uma empresa que não existe nos parceiros deste espaço de trabalho.',
    ],
    [
      'message-flow-same-pool',
      'mf-pedido',
      undefined,
      'O fluxo de mensagem "Pedido" liga dois pontos do mesmo participante, e ele só liga participantes diferentes.',
    ],
    [
      'message-flow-end-unknown',
      'mf-pedido',
      'targetRef',
      'O destino do fluxo de mensagem "Pedido" é um participante que não existe.',
    ],
    [
      'message-flow-end-not-allowed',
      'mf-pedido',
      'sourceRef',
      'A origem do fluxo de mensagem "Pedido" é o bloco "Início" (Início), que só pode ser o destino de um fluxo de mensagem.',
    ],
  ])(
    '%s: mostra o texto do serviço, preso ao que ele cita, e leva à aba da colaboração',
    (code, itemId, field, message) => {
      const key = [code, itemId, field].filter(Boolean).join(':');

      const issues = shown({ key, code, itemId, field, message });

      expect(issues).toMatchObject([
        { key, message, itemId, severity: 'error' },
      ]);
      expect(issues.filter(isDeclarationIssue)).toHaveLength(1);
      expect(openingTab({ declarations, issues })).toBe(COLLABORATION_TAB);
    },
  );

  it('version-uses-limit: mostra o texto do serviço como problema do processo inteiro', () => {
    const message =
      'O processo usa mais de 48 conexões e parceiros, o máximo de uma versão.';

    const issues = shown({
      key: 'version-uses-limit',
      code: 'version-uses-limit',
      message,
    });

    expect(issues).toMatchObject([{ message, severity: 'error' }]);
    expect(issues.filter(isDeclarationIssue)).toEqual([]);
  });
});

describe('problemas dos eventos do fluxo', () => {
  function shown(overrides: Partial<ValidationIssue>) {
    const result = { issues: [issue(overrides)], levels: [] };
    return issuesAt({ result, path: [] });
  }

  it('missing-end: mostra o texto do serviço como problema do processo inteiro', () => {
    const message = 'O processo não tem um bloco Fim.';

    const issues = shown({ key: 'missing-end', code: 'missing-end', message });

    expect(issues).toMatchObject([
      { message, severity: 'error', nodeId: undefined },
    ]);
    expect(issues.filter(isDeclarationIssue)).toEqual([]);
  });

  it.each([
    [
      'missing-event-definition',
      'eventDefinitions',
      'Aguardar o pagamento: escolha o evento que o bloco espera.',
    ],
    [
      'conflicting-deadline',
      'deadline',
      'Aguardar o pagamento: a espera por um tempo não aceita prazo; apague o prazo da espera.',
    ],
  ])('%s: o editor acha o problema pelo bloco', (code, field, message) => {
    const issues = shown({
      key: `${code}:espera`,
      code,
      nodeId: 'espera',
      field,
      message,
    });

    expect(
      blockIssue({ issues, codes: [code], nodeId: 'espera' }),
    ).toMatchObject({ message, severity: 'error' });
  });

  it.each([
    [
      'conflicting-timer-field',
      'Esperar: o tempo já está no evento; apague a duração e a data do bloco.',
    ],
    [
      'timer-with-other-events',
      'Esperar: a espera por um tempo não aceita outro evento no mesmo bloco.',
    ],
    [
      'repeated-timer-definition',
      'Esperar: o bloco espera um só tempo; use outro bloco para o segundo.',
    ],
  ])('%s: o editor acha o problema pela definição', (code, message) => {
    const issues = shown({
      key: `${code}:espera:ed-1`,
      code,
      nodeId: 'espera',
      itemId: 'ed-1',
      field: 'eventDefinitions',
      message,
    });

    expect(
      itemIssue({ issues, codes: [code], nodeId: 'espera', itemId: 'ed-1' }),
    ).toMatchObject({ message, severity: 'error' });
  });
});
