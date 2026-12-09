import { act, renderHook, waitFor } from '@testing-library/react';

import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import type {
  ProcessDocumentPayload,
  ValidationIssue,
} from '@/shared/api/process-contract';
import { isRecord } from '@/shared/process/stored-values';

import { sampleProcess } from './model/sample-process';
import type { DocumentValidator } from './use-document-validation';
import { useProcessEditor } from './use-process-editor';

const WORKSPACE = 'w-1';

function issue(overrides: Partial<ValidationIssue>): ValidationIssue {
  return {
    key: 'unreachable:task-1',
    code: 'unreachable',
    severity: 'error',
    message: 'A etapa não é alcançada a partir do Início.',
    ...overrides,
  };
}

function subprocessIdOf(document: ProcessDocumentPayload): string | undefined {
  const { graph } = document;
  if (!isRecord(graph) || !Array.isArray(graph.nodes)) {
    return undefined;
  }
  const found = graph.nodes.find(
    (node) => isRecord(node) && node.type === 'subprocess',
  );
  return isRecord(found) && typeof found.id === 'string' ? found.id : undefined;
}

function validatorOf(api: FakeProcessApi): DocumentValidator {
  return (document) =>
    api.validateDocument({
      workspaceId: WORKSPACE,
      processId: 'p-1',
      document,
    });
}

function setup(api: FakeProcessApi) {
  let next = 0;
  const createId = () => {
    next += 1;
    return `new-${next}`;
  };
  return renderHook(() =>
    useProcessEditor({
      initial: sampleProcess,
      createId,
      validator: validatorOf(api),
    }),
  );
}

describe('useProcessEditor com a validação do serviço', () => {
  it('mostra no nível principal os problemas que o serviço devolveu', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    api.respondValidation(() => ({
      issues: [
        issue({ nodeId: 'task-1' }),
        issue({
          key: 'duplicate-lane:l-1',
          code: 'duplicate-lane',
          laneId: 'l-1',
          message: 'Duas raias têm o mesmo nome.',
        }),
      ],
      levels: [],
    }));

    const { result } = setup(api);
    await waitFor(() => expect(result.current.issues).toHaveLength(2));

    expect(result.current.issues).toEqual([
      {
        key: 'unreachable:task-1',
        message: 'A etapa não é alcançada a partir do Início.',
        severity: 'error',
        nodeId: 'task-1',
        edgeId: undefined,
      },
      {
        key: 'duplicate-lane:l-1',
        message: 'Duas raias têm o mesmo nome.',
        severity: 'error',
        nodeId: undefined,
        edgeId: undefined,
      },
    ]);
    expect(result.current.validation.status).toBe('ready');
  });

  it('conta como erros do processo só os erros do nível principal', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    api.respondValidation(() => ({
      issues: [
        issue({ nodeId: 'task-1' }),
        issue({ key: 'x', severity: 'warning', nodeId: 'end' }),
      ],
      levels: [{ path: ['sub'], issues: [issue({ nodeId: 'in' })] }],
    }));

    const { result } = setup(api);
    await waitFor(() => expect(result.current.validation.status).toBe('ready'));

    expect(result.current.validation.errors).toBe(1);
  });

  it('mostra os problemas de dentro do subprocesso pelo caminho do nível aberto', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    api.respondValidation((document) => {
      const subprocessId = subprocessIdOf(document);
      return {
        issues: [issue({ nodeId: 'task-1' })],
        levels:
          subprocessId === undefined
            ? []
            : [
                {
                  path: [subprocessId],
                  issues: [
                    issue({
                      key: 'missing-start',
                      code: 'missing-start',
                      message: 'O processo não tem um bloco Início.',
                    }),
                  ],
                },
              ],
      };
    });
    const { result } = setup(api);
    act(() =>
      result.current.addBlock({ kind: 'subprocess', position: { x: 0, y: 0 } }),
    );
    const subprocessId = result.current.graph.nodes.at(-1)?.id ?? '';
    await waitFor(() =>
      expect(result.current.issues.map((item) => item.key)).toEqual([
        'unreachable:task-1',
      ]),
    );

    act(() => result.current.openSubprocess(subprocessId));

    expect(result.current.issues.map((item) => item.key)).toEqual([
      'missing-start',
    ]);
    act(() => result.current.openLevel(0));
    expect(result.current.issues.map((item) => item.key)).toEqual([
      'unreachable:task-1',
    ]);
  });

  it('não mostra problemas sem validador, como o editor avulso', () => {
    const { result } = renderHook(() =>
      useProcessEditor({ initial: sampleProcess }),
    );

    expect(result.current.issues).toEqual([]);
    expect(result.current.validation.status).toBe('off');
    expect(result.current.validation.errors).toBe(0);
  });

  it('continua editando quando a validação falha', async () => {
    const api = fakeProcessApi([{ name: 'A' }]);
    api.failNext('validateDocument', {
      ok: false,
      error: { kind: 'network', message: 'Sem rede.' },
    });

    const { result } = setup(api);
    await waitFor(() =>
      expect(result.current.validation.status).toBe('failed'),
    );
    act(() =>
      result.current.addBlock({ kind: 'task', position: { x: 0, y: 80 } }),
    );

    expect(result.current.validation.failure).toBe('Sem rede.');
    expect(result.current.graph.nodes.length).toBeGreaterThan(
      sampleProcess.nodes.length,
    );
  });
});
