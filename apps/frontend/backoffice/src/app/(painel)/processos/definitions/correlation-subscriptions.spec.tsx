import { fireEvent, screen, within } from '@testing-library/react';

import type { Graph } from '../model/blocks';
import type {
  CorrelationSubscription,
  Declarations,
} from '../model/declarations';
import {
  CORRELATION_DECLARATIONS,
  SAMPLE_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from '../model/declarations-test-kit';
import { block } from '../model/test-graph';
import {
  type DefinitionsHarnessParams,
  openDefinitionsTab,
} from './definitions-test-kit';

const CARD = 'Assinatura da chave Pedido';
const [SUBSCRIPTION] = SUBSCRIBED_DECLARATIONS.correlationSubscriptions;
const [BINDING] = SUBSCRIPTION.bindings;

const GRAPH: Graph = {
  nodes: [
    block({
      id: 'pedir',
      type: 'human-task',
      data: {
        label: 'Pedido',
        fields: [{ id: 'f-1', label: 'Valor', type: 'number', required: true }],
      },
    }),
  ],
  edges: [],
};

const openTab = (params: DefinitionsHarnessParams) =>
  openDefinitionsTab({ ...params, tab: 'Correlação' });

const region = (name: string) => within(screen.getByRole('region', { name }));

function withSubscription(
  change: Partial<CorrelationSubscription>,
): Declarations {
  return {
    ...SUBSCRIBED_DECLARATIONS,
    correlationSubscriptions: [{ ...SUBSCRIPTION, ...change }],
  };
}

const type = (label: string, value: string) =>
  fireEvent.change(region(CARD).getByLabelText(label), { target: { value } });

const createButton = () =>
  screen.queryByRole('button', { name: 'Nova assinatura' });

describe('CorrelationSubscriptions', () => {
  it('sem chave de correlação, pede que se crie uma antes', () => {
    openTab({ initial: SAMPLE_DECLARATIONS });

    expect(
      screen.getByText(
        'Nenhuma assinatura de correlação definida. Crie antes uma chave de correlação.',
      ),
    ).toBeTruthy();
    expect(createButton()).toBeNull();
  });

  it('diz que o valor sai dos dados, acompanha a mudança deles e vale para todas as esperas', () => {
    openTab({ initial: CORRELATION_DECLARATIONS });
    const section = region('Assinaturas de correlação');

    expect(
      section.getByText(
        /acompanha a mudança deles; a mensagem nunca o preenche\. A mesma mensagem chega a todas as esperas em que a chave casar/,
      ),
    ).toBeTruthy();
    expect(section.getByText(/são as mensagens que preenchem/)).toBeTruthy();
  });

  it('cria a assinatura da chave que ainda não tem uma, com o vínculo só quando a pessoa o escreve', () => {
    const seen = openTab({ initial: CORRELATION_DECLARATIONS });

    fireEvent.click(createButton() as HTMLElement);
    expect(seen.current.correlationSubscriptions).toEqual([
      { id: 'novo-1', correlationKeyRef: 'k-pedido', bindings: [] },
    ]);
    expect(createButton()).toBeNull();
    type('Expressão de Valor do pedido', 'etapas.pedido.valor');

    expect(seen.current.correlationSubscriptions[0].bindings).toEqual([
      {
        id: 'novo-2',
        correlationPropertyRef: 'p-valor',
        dataPath: 'etapas.pedido.valor',
      },
    ]);
  });
});

describe('CorrelationSubscriptionCard', () => {
  it('muda a expressão e a documentação do vínculo e da assinatura', () => {
    const seen = openTab({ initial: SUBSCRIBED_DECLARATIONS });

    type('Expressão de Valor do pedido', 'etapas.compra.total');
    type('Documentação do vínculo', 'O total da compra.');
    type('Documentação', 'Acha a compra.');

    expect(seen.current.correlationSubscriptions).toEqual([
      {
        ...SUBSCRIPTION,
        documentation: [{ text: 'Acha a compra.' }],
        bindings: [
          {
            ...BINDING,
            dataPath: 'etapas.compra.total',
            documentation: [{ text: 'O total da compra.' }],
          },
        ],
      },
    ]);
  });

  it('troca a chave por outra livre e tira o vínculo que ela não tem', () => {
    const seen = openTab({ initial: SUBSCRIBED_DECLARATIONS });

    type('Chave', 'k-motivo');

    expect(seen.current.correlationSubscriptions).toEqual([
      { ...SUBSCRIPTION, correlationKeyRef: 'k-motivo', bindings: [] },
    ]);
  });

  it('mantém à vista a chave que não existe, para a pessoa escolher outra', () => {
    const seen = openTab({
      initial: withSubscription({ correlationKeyRef: 'k-sumiu' }),
    });
    const card = region('Assinatura da chave k-sumiu');

    expect(
      card.getByRole('option', { name: 'Chave que não existe' }),
    ).toBeTruthy();
    expect(card.getByText(/A chave ainda não tem propriedades/)).toBeTruthy();
    fireEvent.change(card.getByLabelText('Chave'), {
      target: { value: 'k-pedido' },
    });

    expect(seen.current.correlationSubscriptions[0].correlationKeyRef).toBe(
      'k-pedido',
    );
  });

  it('mostra os vínculos repetidos e os de fora da chave e os remove', () => {
    const outside = { correlationPropertyRef: 'p-motivo', dataPath: '' };
    const repeated = { ...BINDING, id: 'b-2', dataPath: 'etapas.outra.valor' };
    const seen = openTab({
      initial: withSubscription({ bindings: [BINDING, outside, repeated] }),
    });
    const loose = within(
      region(CARD).getByRole('list', { name: 'Vínculos que não valem' }),
    );

    expect(
      loose.getAllByRole('listitem').map((item) => item.textContent),
    ).toEqual([
      'Motivo do pedido: sem expressão, de uma propriedade que não é da chave',
      'Valor do pedido: etapas.outra.valor, repetido (vale o primeiro)',
    ]);
    for (const name of ['Motivo do pedido', 'Valor do pedido']) {
      fireEvent.click(
        region(CARD).getByRole('button', {
          name: `Remover o vínculo que não vale de ${name}`,
        }),
      );
    }

    expect(seen.current.correlationSubscriptions[0].bindings).toEqual([
      BINDING,
    ]);
  });

  it('oferece os dados do processo principal e avisa o dado copiado', () => {
    const onPin = vi.fn();
    openTab({ initial: SUBSCRIBED_DECLARATIONS, graph: GRAPH, onPin });

    fireEvent.click(
      region(CARD).getByRole('button', { name: 'Copiar etapas.pedido.valor' }),
    );

    expect(onPin).toHaveBeenCalledWith({
      nodeId: 'pedir',
      stepKey: 'pedido',
      dataKey: 'valor',
      fieldId: 'f-1',
    });
  });

  it('diz quando o processo não oferece dados e quando a propriedade aceita o bloco inteiro', () => {
    const [property, ...others] = SUBSCRIBED_DECLARATIONS.correlationProperties;
    openTab({
      initial: {
        ...SUBSCRIBED_DECLARATIONS,
        correlationProperties: [
          { ...property, type: 'pedido_invalido' },
          ...others,
        ],
      },
    });

    expect(
      region(CARD).getByText(/Nenhum bloco do processo principal oferece/),
    ).toBeTruthy();
    expect(
      region(CARD).getByText(/aceita também o bloco inteiro/),
    ).toBeTruthy();
  });

  it('mostra no campo o primeiro problema da propriedade e na lista os demais', () => {
    const itemId = 'a-pedido.p-valor';
    openTab({
      initial: SUBSCRIBED_DECLARATIONS,
      issues: [
        { key: 'um', severity: 'error', itemId, message: 'Está vazia.' },
        { key: 'dois', severity: 'error', itemId, message: 'Está repetida.' },
      ],
    });
    const input = region(CARD).getByLabelText('Expressão de Valor do pedido');
    const note = input.getAttribute('aria-describedby') ?? '';

    expect(document.getElementById(note)?.textContent).toBe('Está vazia.');
    expect(screen.getAllByText('Está vazia.')).toHaveLength(1);
    expect(region(CARD).getByText('Está repetida.')).toBeTruthy();
  });

  it('remove a assinatura', () => {
    const seen = openTab({ initial: SUBSCRIBED_DECLARATIONS });

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Remover a assinatura da chave Pedido',
      }),
    );

    expect(seen.current.correlationSubscriptions).toEqual([]);
  });

  it('só leitura, mostra a assinatura sem edição', () => {
    const outside = {
      correlationPropertyRef: 'p-motivo',
      dataPath: 'etapas.x',
    };
    openTab({
      initial: withSubscription({ bindings: [BINDING, outside] }),
      graph: GRAPH,
      readOnly: true,
    });
    const card = region(CARD);

    for (const label of ['Chave', 'Expressão de Valor do pedido']) {
      expect(card.getByLabelText(label).matches(':disabled')).toBe(true);
    }
    expect(card.queryByRole('button')).toBeNull();
    expect(createButton()).toBeNull();
  });
});
