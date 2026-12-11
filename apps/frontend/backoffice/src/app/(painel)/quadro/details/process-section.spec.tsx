import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import {
  fakeRun,
  fakeRunApi,
  fakeTimelineEntry,
  runRefusal,
} from '@/shared/api/run-api-fake';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';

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

  it('não oferece o vínculo que não vale para o tipo do cartão', async () => {
    renderProcessScreen({
      bindings: [
        testBinding({
          trigger: {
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

  it('aguardando a decisão, mostra a causa e a última mudança, e decide a etapa pelo task', async () => {
    const runs = fakeRunApi([fakeRun()]);
    runs.setTimeline('run-1', [
      fakeTimelineEntry({
        eventId: 'e-2',
        type: 'task.dispatched.v1',
        body: { stepName: 'Revisar contrato' },
      }),
    ]);
    const tasks = fakeTaskApi([fakeTask()]);
    const onAnnounce = vi.fn();
    renderProcessScreen({ runs, tasks, children: section({ onAnnounce }) });

    expect(await screen.findByText('Aguardando sua decisão')).toBeTruthy();
    expect(
      screen.getByText('A etapa "Revisar contrato" espera uma pessoa decidir.'),
    ).toBeTruthy();
    expect(
      screen.getAllByText(/Etapa "Revisar contrato" à espera de uma pessoa/),
    ).not.toHaveLength(0);
    fireEvent.click(screen.getByRole('button', { name: 'Decidir a etapa' }));
    fireEvent.click(
      await screen.findByRole('button', { name: 'Concluir etapa' }),
    );

    await waitFor(() =>
      expect(onAnnounce).toHaveBeenCalledWith(
        'Decisão gravada. O processo segue em instantes.',
      ),
    );
    expect(tasks.decisions).toMatchObject([
      { taskId: 'run-1.a-1', action: 'complete' },
    ]);
  });

  it('sem tasks:complete, diz quem decide e não oferece decidir nem delegar', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      permissions: ['executions:read'],
      children: section(),
    });

    expect(await screen.findByText('Aguardando decisão')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Decidir a etapa' }),
    ).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Delegar a um cartão filho' }),
    ).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Pausar processo' }),
    ).toBeNull();
  });

  it('delega a etapa a um cartão filho e abre o filho', async () => {
    const commands = fakeProcessCommands();
    const onOpenCard = vi.fn();
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      children: section({ commands, onOpenCard }),
    });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Delegar a um cartão filho' }),
    );
    fireEvent.click(
      await screen.findByRole('button', { name: 'Criar cartão filho' }),
    );

    await waitFor(() => expect(onOpenCard).toHaveBeenCalledWith('child-1'));
    expect(commands.delegateTask).toHaveBeenCalledWith({
      cardId: 'card-1',
      taskId: 'run-1.a-1',
    });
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
        'Pausa pedida. As etapas param de aceitar decisão em instantes.',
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
    expect(diagram.getAttribute('href')).toBe('/processos/execucao?run=run-1');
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
});
