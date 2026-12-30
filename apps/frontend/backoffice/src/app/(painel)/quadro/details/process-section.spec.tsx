import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { runRefusal } from '@/shared/api/run-api-fake-rules';

import type { BoardCard } from '../model/board';
import { ProcessSection } from './process-section';
import {
  ALL_PROCESS_PERMISSIONS,
  fakeProcessCommands,
  type ProcessCommandsFake,
  renderProcessScreen,
  testBinding,
} from './process-section-test-kit';

const CARD: BoardCard = { id: 'card-1', title: 'Pedido de compra' };
const RESERVED: BoardCard = {
  ...CARD,
  run: { runId: 'run-1', startPending: false },
};

interface SectionParams {
  readonly card?: BoardCard;
  readonly commands?: ProcessCommandsFake;
  readonly onOpenCard?: (cardId: string) => void;
  readonly onAnnounce?: (text: string) => void;
}

function section(params: SectionParams = {}) {
  const {
    card = RESERVED,
    commands = fakeProcessCommands(),
    onOpenCard = vi.fn(),
    onAnnounce = vi.fn(),
  } = params;
  return (
    <ProcessSection
      card={card}
      commands={commands}
      onOpenCard={onOpenCard}
      onAnnounce={onAnnounce}
    />
  );
}

describe('ProcessSection', () => {
  it('sem processo, diz que o movimento foi salvo e inicia à mão o processo vinculado', async () => {
    const commands = fakeProcessCommands();
    const onAnnounce = vi.fn();
    renderProcessScreen({
      bindings: [testBinding()],
      children: section({ card: CARD, commands, onAnnounce }),
    });

    expect(await screen.findByText('Movimento salvo')).toBeTruthy();
    expect(
      screen.getByText('Nenhum processo está em curso neste cartão.'),
    ).toBeTruthy();
    const choice = await screen.findByLabelText(
      'Iniciar um processo vinculado',
    );
    expect(within(choice).getByRole('option').textContent).toContain(
      'Compras, versão 3',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Iniciar processo' }));

    await waitFor(() =>
      expect(commands.startRun).toHaveBeenCalledWith({
        cardId: 'card-1',
        bindingKey: 'compras',
      }),
    );
    expect(onAnnounce).toHaveBeenCalledWith(
      'Início do processo Compras, versão 3 pedido.',
    );
  });

  it('sem permissão de iniciar, não oferece o início à mão', async () => {
    renderProcessScreen({
      bindings: [testBinding()],
      permissions: ['executions:read'],
      children: section({ card: CARD }),
    });

    expect(await screen.findByText('Movimento salvo')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Iniciar processo' }),
    ).toBeNull();
  });

  it('não oferece o início à mão do vínculo por evento e diz por quê', async () => {
    renderProcessScreen({
      bindings: [
        testBinding({
          trigger: {
            kind: 'event',
            columnId: 'col-1',
            cardTypeMatch: 'default',
            cardTypeId: null,
            starts: [
              {
                nodeId: 's',
                name: 'Pedido chegou',
                kind: 'message',
                eventName: 'pedido.recebido',
              },
            ],
          },
        }),
      ],
      children: section({ card: CARD }),
    });

    expect(
      await screen.findByText(
        /Compras, versão 3: só começa por evento, e não à mão\. Pedido chegou \(Mensagem pedido\.recebido\)/,
      ),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Iniciar processo' }),
    ).toBeNull();
  });

  it('com um vínculo por Início, a pessoa escolhe por qual começar e vê o nome dele', async () => {
    const commands = fakeProcessCommands();
    const startingAt = (startNodeId: string) =>
      testBinding({
        bindingKey: `compras-${startNodeId}`,
        processVersion: 1,
        trigger: {
          kind: 'column',
          columnId: 'col-1',
          cardTypeMatch: 'any',
          cardTypeId: null,
          startNodeId,
        },
      });
    renderProcessScreen({
      bindings: [startingAt('loja'), startingAt('site')],
      processes: fakeProcessApi([
        {
          id: 'p-1',
          name: 'Compras',
          versions: [
            {
              document: {
                version: 2,
                graph: {
                  nodes: [
                    { id: 'loja', type: 'start', data: { label: 'Loja' } },
                    { id: 'site', type: 'start', data: { label: 'Site' } },
                  ],
                  edges: [],
                },
              },
            },
          ],
        },
      ]),
      children: section({ card: CARD, commands }),
    });
    const choice = await screen.findByLabelText(
      'Iniciar um processo vinculado',
    );
    expect(await screen.findByText('Começa pelo Início "Loja".')).toBeTruthy();

    fireEvent.change(choice, { target: { value: 'compras-site' } });
    expect(await screen.findByText('Começa pelo Início "Site".')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Iniciar processo' }));

    await waitFor(() =>
      expect(commands.startRun).toHaveBeenCalledWith({
        cardId: 'card-1',
        bindingKey: 'compras-site',
      }),
    );
  });

  it('não oferece o vínculo que não vale para o tipo do cartão', async () => {
    renderProcessScreen({
      bindings: [
        testBinding({
          trigger: {
            kind: 'column',
            columnId: 'col-1',
            cardTypeMatch: 'catalog',
            cardTypeId: 'tipo-x',
          },
        }),
      ],
      children: section({ card: CARD }),
    });

    expect(
      await screen.findByText(/Nenhum processo vinculado ao quadro vale/),
    ).toBeTruthy();
  });

  it('com a reserva e o 404 do run, mostra o início pendente e lê de novo quando a pessoa pede', async () => {
    const runs = fakeRunApi();
    renderProcessScreen({
      runs,
      children: section({
        card: { ...CARD, run: { runId: 'run-1', startPending: true } },
      }),
    });

    expect(await screen.findByText('Início do processo pendente')).toBeTruthy();
    runs.put(fakeRun());
    fireEvent.click(screen.getByRole('button', { name: 'Ler de novo' }));

    expect(await screen.findByText('Aguardando sua decisão')).toBeTruthy();
  });

  it('pausa o processo pelo run e avisa', async () => {
    const runs = fakeRunApi([fakeRun()]);
    const onAnnounce = vi.fn();
    renderProcessScreen({ runs, children: section({ onAnnounce }) });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Pausar processo' }),
    );

    await waitFor(() =>
      expect(onAnnounce).toHaveBeenCalledWith(
        'Pausa pedida. A execução fica pausada quando as etapas em curso chegarem a um ponto seguro; até lá, as etapas não aceitam decisão.',
      ),
    );
    expect(runs.interventions).toMatchObject([
      { kind: 'pause', runId: 'run-1' },
    ]);
  });

  it('pausado, oferece retomar e mostra a recusa do serviço', async () => {
    const runs = fakeRunApi([fakeRun({ lifecycle: 'paused' })]);
    runs.failNext(
      'resumeRun',
      runRefusal({ status: 409, code: 'run_not_paused' }),
    );
    renderProcessScreen({ runs, children: section() });

    expect(await screen.findByText('Processo pausado')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Retomar processo' }));

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain(
      'A execução não está pausada: não há o que retomar.',
    );
  });

  it('cancela com o motivo, depois da confirmação', async () => {
    const runs = fakeRunApi([fakeRun()]);
    renderProcessScreen({ runs, children: section() });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Cancelar processo' }),
    );
    fireEvent.change(await screen.findByLabelText('Motivo (opcional)'), {
      target: { value: 'Pedido duplicado' },
    });
    const dialog = screen.getByRole('dialog');
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Cancelar processo' }),
    );

    await waitFor(() =>
      expect(runs.interventions).toMatchObject([
        { kind: 'cancel', reason: 'Pedido duplicado' },
      ]),
    );
  });

  it('mostra a falha ao executar, com o motivo do encerramento', async () => {
    const failedRun = fakeRun({
      lifecycle: 'closed',
      activations: [],
      closing: {
        cause: 'failed',
        outcome: null,
        reason: 'A versão foi desativada.',
        closedAt: '2026-12-10T10:00:00.000Z',
      },
    });
    renderProcessScreen({
      runs: fakeRunApi([failedRun]),
      children: section({ card: CARD }),
    });

    expect(await screen.findByText('Falha ao executar')).toBeTruthy();
    expect(screen.getByText('A versão foi desativada.')).toBeTruthy();
    const diagram = screen.getByRole('link', {
      name: 'Ver diagrama da execução',
    });
    expect(diagram.getAttribute('href')).toBe(
      '/processos/execucao?run=run-1&espaco=w-1',
    );
  });

  it('mostra a última execução encerrada do cartão, com o desfecho', async () => {
    const ended = fakeRun({
      runId: 'run-2',
      lifecycle: 'closed',
      activations: [],
      closing: {
        cause: 'completed',
        outcome: { kind: 'completed', label: 'Aprovado' },
        reason: null,
        closedAt: '2026-12-10T10:00:00.000Z',
      },
    });
    renderProcessScreen({
      runs: fakeRunApi([
        fakeRun({ lifecycle: 'closed', activations: [] }),
        ended,
      ]),
      children: section({ card: CARD }),
    });

    expect(
      await screen.findByText('O processo terminou: Aprovado.'),
    ).toBeTruthy();
  });

  it('com a leitura falhando, oferece a nova tentativa', async () => {
    const runs = fakeRunApi([fakeRun()]);
    runs.failNext('viewRun', failed({ kind: 'network' }));
    renderProcessScreen({ runs, children: section() });

    expect(
      await screen.findByText('Não foi possível ler o processo do cartão.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: /Tentar de novo/ }));

    expect(await screen.findByText('Aguardando sua decisão')).toBeTruthy();
  });

  it('sem executions:read, explica a permissão sem chamar o run', () => {
    const runs = fakeRunApi([fakeRun()]);
    renderProcessScreen({
      runs,
      permissions: ALL_PROCESS_PERMISSIONS.filter(
        (permission) => permission !== 'executions:read',
      ),
      children: section(),
    });

    expect(screen.getByText(/pede a permissão de ver execuções/)).toBeTruthy();
  });

  it('diz no cartão o evento e o Início que começaram a execução', async () => {
    const run = fakeRun({
      trigger: 'event',
      start: {
        step: 'pedido',
        name: 'Pedido chegou',
        kind: 'message',
        eventName: 'pedido.recebido',
      },
    });
    renderProcessScreen({ runs: fakeRunApi([run]), children: section() });

    expect(
      await screen.findByText(
        /iniciado pela mensagem pedido\.recebido, no Início "Pedido chegou"\./,
      ),
    ).toBeTruthy();
  });
});
