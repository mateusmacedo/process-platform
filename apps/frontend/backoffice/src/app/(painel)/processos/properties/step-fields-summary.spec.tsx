import { fireEvent, render, screen, within } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import type { ProcessIssue } from '../model/issues';
import { block } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { StepFieldsSummary } from './step-fields-summary';

const amount: StepField = {
  id: 'f-valor',
  label: 'Valor',
  type: 'number',
  required: true,
};

const origin: StepField = {
  id: 'f-origem',
  label: 'Origem',
  type: 'choice',
  required: false,
  options: ['Loja'],
};

interface RenderSummaryParams {
  readonly type?: string;
  readonly fields?: readonly StepField[];
  readonly issues?: readonly ProcessIssue[];
}

function renderSummary({
  type = 'task',
  fields,
  issues = [],
}: Readonly<RenderSummaryParams> = {}) {
  const graph = toProcessGraph({
    nodes: [block({ id: 'step', type, data: { fields } })],
    edges: [],
  });
  const onOpen = vi.fn();
  render(
    <StepFieldsSummary
      node={graph.nodes[0] as ProcessNode}
      issues={issues}
      onOpen={onOpen}
    />,
  );
  return onOpen;
}

function items() {
  return screen.getAllByRole('listitem').map((item) => item.textContent);
}

describe('StepFieldsSummary', () => {
  it.each([
    ['task', 'Campos a preencher'],
    ['approval', 'Campos a preencher'],
    ['for-each', 'Campos do resultado de cada item'],
    ['script-task', 'Resultados do script'],
  ])('dá ao resumo do bloco %s a legenda "%s"', (type, legend) => {
    renderSummary({ type });

    expect(screen.getByRole('group', { name: legend })).toBeTruthy();
  });

  it('diz que a etapa é resolvida sem preencher nada quando não há campos', () => {
    renderSummary();

    expect(
      screen.getByText('Nenhum campo: a etapa é resolvida sem preencher nada.'),
    ).toBeTruthy();
    expect(screen.queryByRole('list')).toBeNull();
  });

  it('pede ao menos um resultado ao script', () => {
    renderSummary({ type: 'script-task' });

    expect(
      screen.getByText(
        'Nenhum resultado: declare ao menos um para o script devolver.',
      ),
    ).toBeTruthy();
  });

  it('lista cada campo com o nome, o tipo e a obrigatoriedade', () => {
    renderSummary({ fields: [amount, origin] });

    expect(items()).toEqual([
      'Valor (Número, obrigatório)',
      'Origem (Lista de opções)',
    ]);
    expect(screen.queryByText('Confira este campo')).toBeNull();
  });

  it('chama o campo sem nome pela posição e pede para conferir', () => {
    renderSummary({ fields: [amount, { ...origin, label: '' }] });

    expect(items()[1]).toBe('Campo 2 (Lista de opções)Confira este campo');
  });

  it('pede para conferir só o campo que a validação aponta', () => {
    renderSummary({
      fields: [amount, origin],
      issues: [
        {
          key: 'field-initial:step:f-origem',
          nodeId: 'step',
          severity: 'error',
          message: 'Valor inicial inválido.',
        },
      ],
    });

    const [first, second] = screen.getAllByRole('listitem');

    expect(within(first).queryByText('Confira este campo')).toBeNull();
    expect(within(second).getByText('Confira este campo')).toBeTruthy();
  });

  it('abre o construtor pelo botão', () => {
    const onOpen = renderSummary({ fields: [amount] });

    fireEvent.click(screen.getByRole('button', { name: 'Abrir o construtor' }));

    expect(onOpen).toHaveBeenCalledTimes(1);
  });

  it('mostra a regra de exibição do campo e a que deixou de valer', () => {
    renderSummary({
      fields: [
        { ...origin, key: 'origem' },
        { ...amount, visibleWhen: 'formulario.origem == "Loja"' },
        {
          ...amount,
          id: 'f-nota',
          label: 'Nota',
          visibleWhen: 'formulario.sumiu == 1',
        },
      ],
    });

    expect(items()[1]).toContain('Aparece quando Origem for igual a Loja.');
    expect(items()[2]).toContain('Regra sem efeito.');
  });
});

describe('StepFieldsSummary com grupo', () => {
  it('lista os subcampos do grupo', () => {
    renderSummary({
      fields: [
        {
          id: 'g',
          label: 'Sócios',
          type: 'group',
          required: false,
          fields: [{ id: 's', label: 'Nome', type: 'text', required: true }],
        },
      ],
    });

    expect(items()).toEqual([
      expect.stringContaining('Sócios (Grupo que se repete, 1 subcampo)'),
      'Nome (Texto curto, obrigatório)',
    ]);
  });
});
