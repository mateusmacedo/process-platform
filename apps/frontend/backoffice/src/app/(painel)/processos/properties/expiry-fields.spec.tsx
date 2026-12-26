import { fireEvent, render, screen, within } from '@testing-library/react';
import type { Mock } from 'vitest';

import type { BlockData } from '../model/blocks';
import { block } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import {
  dueInPatch,
  ExpiryAssigneeField,
  ExpiryPolicyField,
  expiryPatch,
} from './expiry-fields';
import type { FieldProps, Update } from './field-controls';

const DUE_IN = { amount: 2, unit: 'days' } as const;
const POLICY = 'Quando o prazo vencer';
const ASSIGNEE = 'Responsável da reatribuição';

function nodeWith(data: Partial<BlockData>): ProcessNode {
  const graph = toProcessGraph({
    nodes: [
      block({
        id: 'fill',
        type: 'human-task',
        data: { label: 'Preencher', ...data },
      }),
    ],
    edges: [],
  });
  return graph.nodes[0] as ProcessNode;
}

function props(
  field: FieldProps['field'],
  data: Partial<BlockData>,
  update: Update,
): FieldProps {
  const node = nodeWith(data);
  return {
    field,
    node,
    graph: { nodes: [node], edges: [] },
    lanes: [],
    update,
  };
}

function renderPolicy(data: Partial<BlockData>): Mock<Update> {
  const update = vi.fn<Update>();
  render(<ExpiryPolicyField {...props('onExpiry', data, update)} />);
  return update;
}

describe('ExpiryPolicyField', () => {
  it('não aparece sem prazo de atendimento', () => {
    renderPolicy({});

    expect(screen.queryByLabelText(POLICY)).toBeNull();
  });

  it('diz, na etapa que se repete, o que acontece com a instância vencida, sem falar da saída que não existe', () => {
    renderPolicy({
      dueIn: DUE_IN,
      repetition: { mode: 'parallel', source: { kind: 'candidates' } },
    });

    const select = screen.getByLabelText(POLICY);
    expect(
      within(select).getByRole('option', {
        name: 'Encerrar a instância sem resposta',
      }),
    ).toBeTruthy();
    expect(
      screen.getByText(
        'A instância vencida termina sem resposta, e a etapa segue com as outras.',
      ),
    ).toBeTruthy();
    expect(screen.queryByText(/saída "Prazo expirado"/)).toBeNull();
  });

  it('oferece as três políticas e começa pela saída "Prazo expirado", que é o padrão', () => {
    renderPolicy({ dueIn: DUE_IN });

    const select = screen.getByLabelText(POLICY) as HTMLSelectElement;
    const options = within(select)
      .getAllByRole('option')
      .map((option) => option.textContent);
    expect(options).toEqual([
      'Seguir pela saída "Prazo expirado"',
      'Abrir uma intervenção',
      'Reatribuir a tarefa',
    ]);
    expect(select.value).toBe('expired-path');
    expect(
      screen.getByText('A tarefa vencida segue pela saída "Prazo expirado".'),
    ).toBeTruthy();
  });

  it('mostra a política gravada e avisa que a saída de vencimento some', () => {
    renderPolicy({ dueIn: DUE_IN, onExpiry: 'open-incident' });

    expect((screen.getByLabelText(POLICY) as HTMLSelectElement).value).toBe(
      'open-incident',
    );
    expect(
      screen.getByText(/A saída "Prazo expirado" deixa de existir/),
    ).toBeTruthy();
  });

  it('abrir intervenção grava a política e tira o responsável da reatribuição', () => {
    const update = renderPolicy({ dueIn: DUE_IN });

    fireEvent.change(screen.getByLabelText(POLICY), {
      target: { value: 'open-incident' },
    });

    expect(update).toHaveBeenCalledWith({
      onExpiry: 'open-incident',
      expiryAssignee: undefined,
    });
  });

  it('reatribuir grava a política e guarda o responsável que já havia', () => {
    const update = renderPolicy({ dueIn: DUE_IN });

    fireEvent.change(screen.getByLabelText(POLICY), {
      target: { value: 'reassign' },
    });

    expect(update).toHaveBeenCalledWith({ onExpiry: 'reassign' });
  });

  it('voltar ao padrão apaga a política em vez de gravá-la', () => {
    const update = renderPolicy({ dueIn: DUE_IN, onExpiry: 'reassign' });

    fireEvent.change(screen.getByLabelText(POLICY), {
      target: { value: 'expired-path' },
    });

    expect(update).toHaveBeenCalledWith({
      onExpiry: undefined,
      expiryAssignee: undefined,
    });
  });
});

describe('ExpiryAssigneeField', () => {
  function renderAssignee(data: Partial<BlockData>): Mock<Update> {
    const update = vi.fn<Update>();
    render(<ExpiryAssigneeField {...props('expiryAssignee', data, update)} />);
    return update;
  }

  it.each([
    ['sem prazo', { onExpiry: 'reassign' as const }],
    ['com a política padrão', { dueIn: DUE_IN }],
    [
      'com a política de abrir intervenção',
      { dueIn: DUE_IN, onExpiry: 'open-incident' as const },
    ],
  ])('não aparece %s', (_name, data) => {
    renderAssignee(data);

    expect(screen.queryByLabelText(ASSIGNEE)).toBeNull();
  });

  it('com a política de reatribuir, escolhe o responsável no campo da reatribuição, e não no da tarefa', () => {
    const update = renderAssignee({
      dueIn: DUE_IN,
      onExpiry: 'reassign',
      expiryAssignee: { kind: 'role', id: 'r-1' },
    });

    const select = screen.getByLabelText(ASSIGNEE) as HTMLSelectElement;
    expect(select.value).toBe('role');
    fireEvent.change(select, { target: { value: 'card-assignee' } });

    expect(update).toHaveBeenCalledWith({
      expiryAssignee: { kind: 'card-assignee' },
    });
  });

  it('voltar a "qualquer membro" tira o responsável da reatribuição', () => {
    const update = renderAssignee({
      dueIn: DUE_IN,
      onExpiry: 'reassign',
      expiryAssignee: { kind: 'person', id: 'p-1' },
    });

    fireEvent.change(screen.getByLabelText(ASSIGNEE), {
      target: { value: 'anyone' },
    });

    expect(update).toHaveBeenCalledWith({ expiryAssignee: undefined });
  });
});

describe('dueInPatch e expiryPatch', () => {
  it('tirar o prazo tira a política e o responsável dela', () => {
    expect(dueInPatch(undefined)).toEqual({
      dueIn: undefined,
      onExpiry: undefined,
      expiryAssignee: undefined,
    });
    expect(dueInPatch(DUE_IN)).toEqual({ dueIn: DUE_IN });
  });

  it('só a política de reatribuir guarda o responsável', () => {
    expect(expiryPatch('reassign')).toEqual({ onExpiry: 'reassign' });
    expect(expiryPatch('open-incident')).toEqual({
      onExpiry: 'open-incident',
      expiryAssignee: undefined,
    });
  });
});
