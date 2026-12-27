/** A simulação de um processo que uma pessoa pode começar por mais de um Início, ou que um evento começa. */
import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { flushSync } from 'react-dom';
import { createRoot } from 'react-dom/client';

import type { SimulationResult } from '@/shared/api/process-simulation-contract';
import type { GraphNode } from './model/blocks';
import { EVENT_DECLARATIONS } from './model/declarations-test-kit';
import { DOCUMENT_VERSION } from './model/document';
import { block } from './model/test-graph';
import { mockReactFlow } from './react-flow-test-setup';
import { SimulationDialog } from './simulation-dialog';
import {
  openStep,
  resultOf,
  type SimulatorKit,
  simulatorAnswering,
} from './simulation-test-kit';

mockReactFlow();

const STORE = block({ id: 'loja', type: 'start', data: { label: 'Loja' } });
const ROUTINE = block({
  id: 'rotina',
  type: 'start',
  data: {
    label: 'Rotina',
    eventDefinitions: [{ id: 'd-tempo', type: 'timer', timeCycle: 'R/P1D' }],
  },
});
const ORDER = block({
  id: 'pedido',
  type: 'start',
  data: {
    label: 'Pedido chegou',
    eventDefinitions: [
      { id: 'd-pedido', type: 'message', messageRef: 'm-pedido' },
    ],
  },
});

const RUNNING: SimulationResult = resultOf({
  trail: [
    {
      type: 'process-started',
      at: {
        step: 'pedido',
        name: 'Pedido chegou',
        event: { kind: 'message', eventName: 'pedido.recebido' },
      },
    },
  ],
  open: [openStep()],
});

function dialogOf(nodes: readonly GraphNode[], kit: SimulatorKit) {
  return (
    <SimulationDialog
      document={{
        version: DOCUMENT_VERSION,
        lanes: [],
        graph: { nodes, edges: [] },
        declarations: EVENT_DECLARATIONS,
      }}
      simulator={kit.simulator}
      onClose={vi.fn()}
    />
  );
}

function open(nodes: readonly GraphNode[], kit: SimulatorKit) {
  const asked = vi.spyOn(kit.api, 'simulateProcess');
  render(dialogOf(nodes, kit));
  return asked;
}

/** Desenha a janela e para antes de o CoreUI a mover para o `body`, o que o `render` da biblioteca de testes não mostra. */
function openInPlace(nodes: readonly GraphNode[], kit: SimulatorKit) {
  const place = document.body.appendChild(document.createElement('div'));
  const root = createRoot(place);
  onTestFinished(() => {
    root.unmount();
    place.remove();
  });
  flushSync(() => root.render(dialogOf(nodes, kit)));
  return place;
}

const chooser = () =>
  screen.getByRole<HTMLSelectElement>('combobox', {
    name: 'Por onde começar',
  });
const choose = (value: string) =>
  fireEvent.change(chooser(), { target: { value } });
const begin = () =>
  fireEvent.click(screen.getByRole('button', { name: 'Começar a simulação' }));

describe('escolha do Início na simulação', () => {
  it('não pergunta com um só Início sem gatilho e não o cita no pedido', async () => {
    const asked = open(
      [STORE],
      simulatorAnswering(() => RUNNING),
    );

    await screen.findByRole('list', { name: 'Etapas ativas' });

    expect(asked.mock.calls[0]?.[0]).not.toHaveProperty('start');
  });

  it('oferece os Inícios sem gatilho e os por evento antes de chamar o serviço', () => {
    const asked = open(
      [STORE, ROUTINE, ORDER],
      simulatorAnswering(() => RUNNING),
    );

    expect(
      within(chooser())
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual([
      'Loja: sem gatilho',
      'Rotina: Tempo',
      'Pedido chegou: Mensagem pedido.recebido',
    ]);
    expect(asked).not.toHaveBeenCalled();
    expect(
      screen.getByText('Começa como quando uma pessoa ou a coluna inicia.'),
    ).toBeTruthy();
  });

  it('começa pelo Início sem gatilho ou pelo tempo, sem pedir dado nenhum', async () => {
    const asked = open(
      [STORE, ROUTINE],
      simulatorAnswering(() => RUNNING),
    );

    choose('rotina:d-tempo');
    expect(screen.getByText(/^A simulação não espera/)).toBeTruthy();
    begin();
    await screen.findByRole('list', { name: 'Etapas ativas' });

    expect(asked.mock.calls[0]?.[0].start).toEqual({
      nodeId: 'rotina',
      definitionId: 'd-tempo',
    });
  });

  it('manda a mensagem que inicia com os valores dela e diz na trilha por onde começou', async () => {
    const asked = open(
      [ORDER],
      simulatorAnswering(() => RUNNING),
    );

    fireEvent.change(screen.getByLabelText('Motivo (obrigatório)'), {
      target: { value: 'Compra nova' },
    });
    begin();
    const trail = await screen.findByRole('list', { name: 'Trilha' });

    expect(asked.mock.calls[0]?.[0].start).toMatchObject({
      nodeId: 'pedido',
      definitionId: 'd-pedido',
      values: { motivo: 'Compra nova' },
    });
    expect(trail.textContent).toContain(
      'Processo iniciado pela mensagem pedido.recebido, no Início "Pedido chegou".',
    );
  });

  it('guarda o que a pessoa escolheu enquanto a janela ainda abria', async () => {
    vi.stubGlobal('IS_REACT_ACT_ENVIRONMENT', false);
    const place = openInPlace(
      [STORE, ORDER],
      simulatorAnswering(() => RUNNING),
    );
    expect(place.contains(chooser())).toBe(true);

    choose('pedido:d-pedido');
    await waitFor(() => expect(place.contains(chooser())).toBe(false));

    expect(chooser().value).toBe('pedido:d-pedido');
  });

  it('recomeçar volta à escolha do Início', async () => {
    open(
      [STORE, ORDER],
      simulatorAnswering(() => RUNNING),
    );
    begin();
    await screen.findByRole('list', { name: 'Etapas ativas' });

    fireEvent.click(screen.getByRole('button', { name: 'Recomeçar' }));

    expect(chooser().value).toBe('loja');
  });

  it('mostra por que o serviço não começou pelo Início escolhido', async () => {
    const refused = resultOf({
      status: 'not-started',
      issues: [
        {
          code: 'unknown-start-event',
          step: null,
          nodeId: 'pedido',
          answer: null,
          message: 'O Início não tem esse evento.',
        },
      ],
    });
    open(
      [ORDER],
      simulatorAnswering(() => refused),
    );

    begin();

    expect((await screen.findByRole('alert')).textContent).toBe(
      'O Início não tem esse evento.',
    );
  });
});
