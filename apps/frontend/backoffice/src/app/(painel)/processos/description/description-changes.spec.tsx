import { act, fireEvent } from '@testing-library/react';

import { mockReactFlow } from '../react-flow-test-setup';
import {
  body,
  canvasText,
  describing,
  finish,
  operation,
  preview,
  processesWith,
  reveal,
  send,
  step,
} from './description-test-kit';

mockReactFlow();

afterEach(() => {
  vi.useRealTimers();
  window.sessionStorage.clear();
  window.history.replaceState(null, '', '/');
});

const EXISTING = {
  nodes: [
    {
      id: 'old-1',
      type: 'human-task',
      position: { x: 0, y: 0 },
      data: {
        label: 'Antiga',
        candidates: [{ kind: 'role', id: 'r-9' }],
        fields: [
          {
            id: 'f-valor',
            key: 'valor',
            label: 'Valor',
            type: 'number',
            required: true,
          },
          {
            id: 'f-just',
            key: 'justificativa',
            label: 'Justificativa',
            type: 'long-text',
            required: false,
            visibleWhen: 'formulario.valor > 500',
          },
        ],
      },
    },
    {
      id: 'old-2',
      type: 'decision',
      position: { x: 0, y: 160 },
      data: {
        label: 'Escolher',
        automatic: true,
        branches: [
          {
            id: 'old-b',
            label: 'Alto',
            condition: 'etapas.antiga.valor > 500',
          },
          { id: 'old-c', label: 'Demais' },
        ],
        defaultBranchId: 'old-c',
      },
    },
  ],
  edges: [{ id: 'e-1', source: 'old-1', target: 'old-2', sourceHandle: 'out' }],
};

/** Uma proposta que altera o que já existe; o bloco novo só garante que a prévia aparece. */
async function altering(
  values: Parameters<typeof operation>[0],
  alsoNewBlock = true,
) {
  const screen = await describing({ processes: processesWith(EXISTING) });
  expect(canvasText()).toContain('Antiga');
  send(screen, [
    ...(alsoNewBlock ? [[step('n9', 'end', 'Encerrar'), ''] as const] : []),
    [operation(values), ''],
  ]);
  finish(screen);
  await reveal(2);
  return screen;
}

const DEFAULT_BRANCH = {
  type: 'setDefaultBranch',
  nodeId: 'old-2',
  branchId: 'old-b',
} as const;

describe('Descrever processo: antes e depois do que já existe', () => {
  it('mostra o ramo padrão', async () => {
    await altering(DEFAULT_BRANCH);

    expect(preview().getByText(/Encerrar/)).toBeTruthy();
    expect(
      body().getByRole('region', { name: /proposta/i }).textContent,
    ).toMatch(/Antes[\s\S]*Demais[\s\S]*Depois[\s\S]*Alto/i);
  });

  it('mostra a proposta que só altera o que já existe', async () => {
    await altering(DEFAULT_BRANCH, false);

    expect(body().queryByRole('region', { name: /proposta/i })).not.toBeNull();
  });

  it('mostra a condição do ramo', async () => {
    await altering({
      type: 'setBranchComparison',
      nodeId: 'old-2',
      branchId: 'old-b',
      dataNodeId: 'old-1',
      dataKey: 'valor',
      operator: '>',
      value: '1000',
    });

    expect(
      body().getByRole('region', { name: /proposta/i }).textContent,
    ).toMatch(/Antes[\s\S]*500[\s\S]*Depois[\s\S]*1\.?000/i);
  });

  it('mostra a regra de exibição do campo', async () => {
    await altering({
      type: 'setFieldRule',
      nodeId: 'old-1',
      fieldId: 'f-just',
      dataKey: 'valor',
      operator: '>',
      value: '1000',
    });

    expect(
      body().getByRole('region', { name: /proposta/i }).textContent,
    ).toMatch(/Antes[\s\S]*500[\s\S]*Depois[\s\S]*1\.?000/i);
  });

  it('mostra o campo acrescentado a um formulário', async () => {
    await altering({
      type: 'addField',
      id: 'f9',
      nodeId: 'old-1',
      label: 'Centro de custo',
      fieldType: 'short-text',
      key: 'centro',
    });

    expect(
      body().getByRole('region', { name: /proposta/i }).textContent,
    ).toMatch(/Antes[\s\S]*Depois[\s\S]*Centro de custo/i);
  });

  it('mostra o responsável, pelo nome do bloco', async () => {
    await altering({
      type: 'setAssignee',
      nodeId: 'old-1',
      assignee: 'Diretoria',
    });

    const field = body().getByRole('combobox', {
      name: 'Responsável de Antiga',
    });
    await act(async () => {
      fireEvent.change(field, { target: { value: 'any' } });
    });

    expect(
      body().getByRole('region', { name: /proposta/i }).textContent,
    ).toMatch(/Antes[\s\S]*Depois[\s\S]*Qualquer membro/i);
  });
});
