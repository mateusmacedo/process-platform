import { fireEvent, screen, within } from '@testing-library/react';

import {
  fakeRun,
  fakeRunApi,
  fakeSignalActivation,
} from '@/shared/api/run-api-fake';
import { fakePending } from '@/shared/api/run-api-fake-rules';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';

import type { BoardCard } from '../model/board';
import { ProcessSection } from './process-section';
import {
  fakeProcessCommands,
  renderProcessScreen,
} from './process-section-test-kit';

const RESERVED: BoardCard = {
  id: 'card-1',
  title: 'Pedido de compra',
  run: { runId: 'run-1', startPending: false },
};
const DECIDE = { name: 'Decidir a etapa' };
const DELEGATE = { name: 'Delegar a um cartão filho' };

function section() {
  return (
    <ProcessSection
      card={RESERVED}
      commands={fakeProcessCommands()}
      onOpenCard={vi.fn()}
      onAnnounce={vi.fn()}
    />
  );
}

function disabled(element: HTMLElement): boolean {
  return (element as HTMLButtonElement).disabled;
}

describe('ProcessSection: pausa solicitada', () => {
  it('diz que a pausa espera o ponto seguro e trava Decidir, Delegar e Pausar, sem travar o cancelamento', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun({ pending: fakePending('pause') })]),
      tasks: fakeTaskApi([fakeTask()]),
      children: section(),
    });

    expect(await screen.findByText('Pausa solicitada')).toBeTruthy();
    expect(
      screen.getByText(
        'O processo pausa quando as etapas em curso chegarem a um ponto seguro. As etapas já não aceitam decisão.',
      ),
    ).toBeTruthy();
    expect(disabled(await screen.findByRole('button', DECIDE))).toBe(true);
    expect(disabled(screen.getByRole('button', DELEGATE))).toBe(true);
    expect(
      disabled(screen.getByRole('button', { name: 'Pausar processo' })),
    ).toBe(true);
    expect(
      disabled(screen.getByRole('button', { name: 'Cancelar processo' })),
    ).toBe(false);
  });

  it('depois do pedido de pausa, a seção lê de novo e mostra a pausa solicitada', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      tasks: fakeTaskApi([fakeTask()]),
      children: section(),
    });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Pausar processo' }),
    );

    expect(await screen.findByText('Pausa solicitada')).toBeTruthy();
    expect(screen.queryByText('Processo pausado')).toBeNull();
  });

  it('continua oferecendo o registro do sinal, que o serviço aceita na pausa', async () => {
    renderProcessScreen({
      runs: fakeRunApi([
        fakeRun({
          pending: fakePending('pause'),
          activations: [fakeSignalActivation()],
        }),
      ]),
      children: section(),
    });

    await screen.findByText('Pausa solicitada');
    const step = screen.getByText('Aguardar o pagamento').closest('li');

    expect(
      within(step as HTMLElement).getByRole('button', {
        name: 'Registrar sinal',
      }),
    ).toBeTruthy();
  });
});

describe('ProcessSection: retomada solicitada', () => {
  it('fica separada do processo pausado e trava Retomar', async () => {
    renderProcessScreen({
      runs: fakeRunApi([
        fakeRun({ lifecycle: 'paused', pending: fakePending('resume') }),
      ]),
      tasks: fakeTaskApi([fakeTask({ state: 'blocked' })]),
      children: section(),
    });

    expect(await screen.findByText('Retomada solicitada')).toBeTruthy();
    expect(screen.queryByText('Processo pausado')).toBeNull();
    expect(
      disabled(screen.getByRole('button', { name: 'Retomar processo' })),
    ).toBe(true);
  });
});
