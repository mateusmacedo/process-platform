/** O vínculo por evento e a escolha do Início na configuração do quadro. */
import { fireEvent, screen, within } from '@testing-library/react';

import { bindingInvalid } from '@/shared/api/binding-api-fake';
import type { FakeProcessSeed } from '@/shared/api/process-api-fake';

import { inUse, renderField } from './process-bindings-test-kit';

const STORE = { id: 'loja', type: 'start', data: { label: 'Loja' } };
const SITE = { id: 'site', type: 'start', data: { label: 'Site' } };
const ORDER = {
  id: 'pedido',
  type: 'start',
  data: {
    label: 'Pedido chegou',
    eventDefinitions: [{ id: 'd-1', type: 'message', messageRef: 'm-1' }],
  },
};
const ROUTINE = {
  id: 'rotina',
  type: 'start',
  data: {
    label: 'Todo dia',
    eventDefinitions: [
      {
        id: 'd-2',
        type: 'timer',
        timeCycle: 'R/2099-01-05T08:00/P1D',
        timeZone: 'America/Sao_Paulo',
      },
    ],
  },
};

function processWith(nodes: readonly object[]): FakeProcessSeed {
  return {
    id: 'p-1',
    name: 'Compras',
    versions: [
      {
        document: {
          version: 2,
          graph: { nodes, edges: [] },
          declarations: { messages: [{ id: 'm-1', name: 'pedido.recebido' }] },
        },
      },
    ],
  };
}

const EVENT_TRIGGER = {
  kind: 'event',
  columnId: 'doing',
  cardTypeMatch: 'default',
  cardTypeId: null,
  starts: [
    { nodeId: 'rotina', name: 'Todo dia', kind: 'timer' },
    {
      nodeId: 'pedido',
      name: 'Pedido chegou',
      kind: 'message',
      eventName: 'pedido.recebido',
    },
  ],
} as const;

async function startNewBinding(): Promise<void> {
  fireEvent.click(
    await screen.findByRole('button', { name: 'Vincular processo' }),
  );
  await screen.findByText('A versão escolhida não tem marcos.');
}

const kindField = () =>
  screen.getByLabelText<HTMLSelectElement>('O que começa o processo');
const activateButton = () =>
  screen.getByRole<HTMLButtonElement>('button', { name: 'Ativar vínculo' });

describe('vínculo por evento', () => {
  it('a versão que só começa por evento já vem por evento, sem tipo de cartão', async () => {
    const { bindings } = renderField({
      processes: [processWith([ORDER, ROUTINE])],
    });
    await startNewBinding();

    expect(kindField().value).toBe('event');
    expect(
      screen.getByText(
        /Pedido chegou \(Mensagem pedido\.recebido\); Todo dia \(Tempo\)/,
      ),
    ).toBeTruthy();
    expect(screen.queryByLabelText('Tipo de cartão')).toBeNull();
    fireEvent.change(screen.getByLabelText('Coluna em que o cartão nasce'), {
      target: { value: 'doing' },
    });
    fireEvent.click(activateButton());
    await screen.findByText(/Vínculo ativado na versão 1\./);

    expect(bindings.activations[0]).toMatchObject({
      trigger: 'event',
      triggerColumnId: 'doing',
    });
    expect(bindings.activations[0]).not.toHaveProperty('cardTypeMatch');
  });

  it('diz que a versão não aceita o gatilho escolhido e não deixa ativar', async () => {
    renderField({ processes: [processWith([ORDER])] });
    await startNewBinding();

    fireEvent.change(kindField(), { target: { value: 'column' } });

    expect(screen.getByText('Esta versão só começa por evento.')).toBeTruthy();
    expect(activateButton().disabled).toBe(true);
  });

  it('com mais de um Início sem gatilho, pede por qual começa', async () => {
    const { bindings } = renderField({
      processes: [processWith([STORE, SITE])],
    });
    await startNewBinding();

    expect(activateButton().disabled).toBe(true);
    fireEvent.change(screen.getByLabelText('Por qual Início começa'), {
      target: { value: 'site' },
    });
    fireEvent.click(activateButton());
    await screen.findByText(/Vínculo ativado na versão 1\./);

    expect(bindings.activations[0]).toMatchObject({
      trigger: 'column',
      startNodeId: 'site',
      cardTypeMatch: 'any',
    });
    expect(await screen.findByText('Começa pelo Início "Site".')).toBeTruthy();
  });

  it('alterar um vínculo por evento o mantém por evento', async () => {
    const { bindings } = renderField({
      processes: [processWith([STORE, ORDER])],
      bindings: [inUse({ trigger: EVENT_TRIGGER })],
    });

    fireEvent.click(await screen.findByRole('button', { name: /^Alterar/ }));
    await screen.findByText('A versão escolhida não tem marcos.');
    expect(kindField().value).toBe('event');
    fireEvent.click(activateButton());
    await screen.findByText(/Vínculo ativado/);

    expect(bindings.activations[0]?.trigger).toBe('event');
  });

  it('mostra o que o dispara, a próxima vez, os eventos recusados e a versão desativada', async () => {
    const process = processWith([ROUTINE, ORDER]);
    renderField({
      processes: [
        {
          ...process,
          versions: [
            { ...process.versions?.[0], active: false },
            { ...process.versions?.[0] },
          ],
        },
      ],
      bindings: [
        inUse({
          trigger: EVENT_TRIGGER,
          occurrences: {
            waiting: 0,
            refused: [{ code: 'automation_chain_limit', count: 1, lastAt: '' }],
          },
        }),
      ],
    });

    const [item] = await screen.findAllByRole('listitem');
    const binding = within(item);
    expect(
      binding.getByText(
        'Começa sozinho por Todo dia (Tempo); Pedido chegou (Mensagem pedido.recebido), e o cartão nasce em Em andamento.',
      ),
    ).toBeTruthy();
    expect(
      await binding.findByText(
        'Todo dia: próxima vez prevista em 05/01/2099 às 08:00 (America/Sao_Paulo).',
      ),
    ).toBeTruthy();
    expect(binding.getByText(/além de 5 vezes seguidas/)).toBeTruthy();
    expect(binding.getByText(/A versão 1 está desativada/)).toBeTruthy();
    fireEvent.click(
      binding.getByRole('button', { name: /^Remover o vínculo/ }),
    );
    expect(binding.getByText(/O tempo, os sinais e as mensagens/)).toBeTruthy();
  });

  it('põe no campo do processo a recusa do nome de mensagem em uso, com o vínculo que o usa', async () => {
    const { bindings } = renderField({ processes: [processWith([ORDER])] });
    const message =
      'A mensagem pedido.recebido já inicia outro processo: o vínculo compras do quadro Suprimentos a recebe.';
    bindings.failNext(
      'activateBinding',
      bindingInvalid([{ name: 'processVersion', message }]),
    );
    await startNewBinding();

    fireEvent.click(activateButton());

    expect(await screen.findByText(message)).toBeTruthy();
  });

  it('mostra a recusa do Início escolhido', async () => {
    const { bindings } = renderField({
      processes: [processWith([STORE, SITE])],
    });
    const message = 'O início escolhido não existe na versão 1 do processo.';
    bindings.failNext(
      'activateBinding',
      bindingInvalid([{ name: 'startNodeId', message }]),
    );
    await startNewBinding();
    fireEvent.change(screen.getByLabelText('Por qual Início começa'), {
      target: { value: 'loja' },
    });

    fireEvent.click(activateButton());

    expect(await screen.findByText(message)).toBeTruthy();
  });

  it('diz quando não conseguiu ler os Inícios da versão', async () => {
    const { processes } = renderField({
      processes: [processWith([ROUTINE])],
      bindings: [inUse({ processVersion: 9, trigger: EVENT_TRIGGER })],
    });

    expect(
      await screen.findByText(/Não foi possível ler os Inícios da versão/),
    ).toBeTruthy();
    expect(processes).toBeDefined();
  });
});
