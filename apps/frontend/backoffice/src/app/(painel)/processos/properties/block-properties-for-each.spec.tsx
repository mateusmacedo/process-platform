import { fireEvent, screen, within } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import type { BlockData, Graph } from '../model/blocks';
import { block, link } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const CEILING_PROBLEM =
  'O número de itens ao mesmo tempo precisa ser um número inteiro de 1 a 100.';

const volumes: StepField = {
  id: 'f-volumes',
  label: 'Volumes',
  type: 'list',
  itemType: 'text',
  required: true,
};

const weight: StepField = {
  id: 'f-peso',
  label: 'Peso',
  type: 'number',
  required: false,
};

/** Listar (com o campo de lista) > Conferir, o "para cada" com os dados dados. */
function forEachGraph(data: Partial<BlockData> = {}): Graph {
  return {
    nodes: [
      block({
        id: 'list',
        type: 'human-task',
        data: { label: 'Listar', fields: [volumes] },
      }),
      block({
        id: 'check',
        type: 'for-each',
        data: { label: 'Conferir', maxConcurrency: 2, ...data },
      }),
    ],
    edges: [link({ source: 'list', target: 'check' })],
  };
}

describe('BlockProperties: "para cada"', () => {
  it('escolhe a lista entre os campos de lista anteriores, grava o caminho e fixa as chaves citadas', () => {
    const commands = renderBlock({ graph: forEachGraph(), nodeId: 'check' });
    const source = screen.getByLabelText<HTMLSelectElement>('Lista de origem');

    expect(source.value).toBe('');
    fireEvent.change(source, {
      target: { value: 'etapas.listar.volumes' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'check',
      patch: { source: 'etapas.listar.volumes' },
    });
    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'list',
      patch: { key: 'listar' },
    });
    expect(commands.updateStepField).toHaveBeenCalledWith({
      nodeId: 'list',
      fieldId: 'f-volumes',
      patch: { key: 'volumes' },
    });
  });

  it('mantém visível o caminho gravado que não é mais uma lista anterior e mostra o problema da validação', () => {
    const message =
      'Conferir: a lista de origem precisa ser um campo de lista de uma etapa anterior, como etapas.<bloco>.<campo>.';
    renderBlock({
      graph: forEachGraph({ source: 'etapas.antigo.itens' }),
      nodeId: 'check',
      issues: [
        {
          key: 'for-each-source-not-list:check',
          message,
          severity: 'error',
          nodeId: 'check',
        },
      ],
    });
    const source = screen.getByLabelText<HTMLSelectElement>('Lista de origem');

    expect(source.value).toBe('etapas.antigo.itens');
    expect(
      screen.getByRole('option', { name: 'Listar: Volumes' }),
    ).toBeTruthy();
    expect(screen.getAllByText(message).length).toBeGreaterThan(0);
  });

  it('avisa quando nenhuma etapa anterior tem campo de lista', () => {
    renderBlock({
      graph: {
        nodes: [block({ id: 'check', type: 'for-each' })],
        edges: [],
      },
      nodeId: 'check',
    });

    expect(
      screen.getByText(/Nenhuma etapa anterior tem um campo de lista/),
    ).toBeTruthy();
  });

  it('grava o teto digitado e avisa o que foge de 1 a 100', () => {
    const commands = renderBlock({
      graph: forEachGraph({ maxConcurrency: 101 }),
      nodeId: 'check',
    });
    const ceiling = screen.getByLabelText<HTMLInputElement>(
      'Itens ao mesmo tempo',
    );

    expect(ceiling.value).toBe('101');
    expect(screen.getByText(CEILING_PROBLEM)).toBeTruthy();
    fireEvent.change(ceiling, { target: { value: '3' } });
    fireEvent.change(ceiling, { target: { value: '' } });

    expect(commands.updateBlock).toHaveBeenNthCalledWith(1, {
      nodeId: 'check',
      patch: { maxConcurrency: 3 },
    });
    expect(commands.updateBlock).toHaveBeenNthCalledWith(2, {
      nodeId: 'check',
      patch: { maxConcurrency: undefined },
    });
  });

  it('resume os campos do resultado de cada item e pede para conferir o de lista que a validação recusa', () => {
    const message =
      'Conferir: o resultado de cada item não pode ser uma lista ("Itens").';
    renderBlock({
      graph: forEachGraph({
        fields: [weight, { ...volumes, id: 'f-itens', label: 'Itens' }],
      }),
      nodeId: 'check',
      issues: [
        {
          key: 'for-each-list-field:f-itens:check',
          message,
          severity: 'error',
          nodeId: 'check',
        },
      ],
    });

    const summary = screen.getByRole('group', {
      name: 'Campos do resultado de cada item',
    });
    const items = within(summary).getAllByRole('listitem');

    expect(items.map((item) => item.textContent)).toEqual([
      'Peso (Número)',
      'Itens (Lista de valores, obrigatório)Confira este campo',
    ]);
    expect(screen.getAllByText(message).length).toBeGreaterThan(0);
  });
});
