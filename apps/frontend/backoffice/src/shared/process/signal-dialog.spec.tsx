import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { ProcessApi } from '@/shared/api/process-api';
import {
  fakeRun,
  fakeRunApi,
  fakeSignalActivation,
} from '@/shared/api/run-api-fake';
import { runRefusal } from '@/shared/api/run-api-fake-rules';

import { panelApiOf, testSession } from './process-providers-test-kit';
import { SignalDialog } from './signal-dialog';
import { type SignalWait, signalWaitOf } from './signal-wait';
import { useSignal } from './use-signal';

const DONE =
  'Sinal registrado. A etapa segue quando o processo aplicar o sinal.';

interface HarnessProps {
  readonly wait: SignalWait;
  readonly onDone: (message: string) => void;
}

function Harness({ wait, onDone }: Readonly<HarnessProps>) {
  const signal = useSignal({
    workspaceId: 'w-1',
    runId: 'run-1',
    onDone,
  });
  return (
    <>
      <button type="button" onClick={() => signal.open(wait)}>
        Abrir
      </button>
      <SignalDialog
        wait={signal.wait}
        busy={signal.busy}
        problem={signal.problem}
        onConfirm={signal.confirm}
        onCancel={signal.close}
      />
    </>
  );
}

function renderHarness(activation = fakeSignalActivation()) {
  const runs = fakeRunApi([fakeRun({ activations: [activation] })]);
  const onDone = vi.fn();
  const wait = signalWaitOf(activation);
  if (wait === null) {
    throw new Error('A ativação do teste precisa esperar um sinal.');
  }
  render(
    <SessionProvider value={testSession()}>
      <PanelApiProvider value={{ ...panelApiOf({} as ProcessApi), runs }}>
        <Harness wait={wait} onDone={onDone} />
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { runs, onDone };
}

async function openDialog() {
  fireEvent.click(screen.getByRole('button', { name: 'Abrir' }));
  return screen.findByRole('dialog', { name: 'Registrar sinal' });
}

describe('SignalDialog', () => {
  it('mostra o evento esperado, registra o sinal com a chave da intenção, avisa e fecha', async () => {
    const { runs, onDone } = renderHarness();
    const dialog = await openDialog();

    expect(within(dialog).getByText('Evento esperado:')).toBeTruthy();
    expect(within(dialog).getByText('pagamento-confirmado')).toBeTruthy();
    expect(within(dialog).queryByLabelText('Nome do evento')).toBeNull();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Registrar sinal' }),
    );

    await waitFor(() => expect(onDone).toHaveBeenCalledWith(DONE));
    expect(runs.signals).toEqual([
      {
        workspaceId: 'w-1',
        runId: 'run-1',
        idempotencyKey: expect.any(String),
        activationId: 'token-3',
        eventName: 'pagamento-confirmado',
      },
    ]);
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
  });

  it('pede o nome do evento quando o nó não o define e só libera o registro depois de digitá-lo', async () => {
    const { runs, onDone } = renderHarness(
      fakeSignalActivation({ eventName: undefined }),
    );
    const dialog = await openDialog();
    const confirm = within(dialog).getByRole('button', {
      name: 'Registrar sinal',
    });

    expect((confirm as HTMLButtonElement).disabled).toBe(true);
    fireEvent.change(within(dialog).getByLabelText('Nome do evento'), {
      target: { value: '  pagamento-externo  ' },
    });
    expect((confirm as HTMLButtonElement).disabled).toBe(false);
    fireEvent.click(confirm);

    await waitFor(() => expect(onDone).toHaveBeenCalledWith(DONE));
    expect(runs.signals).toMatchObject([{ eventName: 'pagamento-externo' }]);
  });

  it('mostra a recusa do serviço dentro da janela e repete a chave ao tentar de novo o mesmo pedido', async () => {
    const { runs, onDone } = renderHarness();
    runs.failNext(
      'sendSignal',
      runRefusal({ status: 409, code: 'activation_not_waiting' }),
    );
    const dialog = await openDialog();
    const confirm = within(dialog).getByRole('button', {
      name: 'Registrar sinal',
    });

    fireEvent.click(confirm);

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      'A etapa não espera mais este evento.',
    );
    expect(onDone).not.toHaveBeenCalled();
    fireEvent.click(confirm);

    await waitFor(() => expect(onDone).toHaveBeenCalledWith(DONE));
    expect(runs.signals).toHaveLength(2);
    expect(runs.signals[1]?.idempotencyKey).toBe(
      runs.signals[0]?.idempotencyKey,
    );
  });

  it('usa outra chave quando o evento digitado muda depois de uma recusa', async () => {
    const { runs, onDone } = renderHarness(
      fakeSignalActivation({ eventName: undefined }),
    );
    runs.failNext(
      'sendSignal',
      runRefusal({ status: 409, code: 'activation_not_waiting' }),
    );
    const dialog = await openDialog();
    const name = within(dialog).getByLabelText('Nome do evento');
    const confirm = within(dialog).getByRole('button', {
      name: 'Registrar sinal',
    });

    fireEvent.change(name, { target: { value: 'primeiro' } });
    fireEvent.click(confirm);
    await within(dialog).findByRole('alert');
    fireEvent.change(name, { target: { value: 'segundo' } });
    fireEvent.click(confirm);

    await waitFor(() => expect(onDone).toHaveBeenCalledWith(DONE));
    expect(runs.signals).toHaveLength(2);
    expect(runs.signals[1]?.idempotencyKey).not.toBe(
      runs.signals[0]?.idempotencyKey,
    );
  });

  it('fechar a janela não envia nada', async () => {
    const { runs, onDone } = renderHarness();
    const dialog = await openDialog();

    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(runs.signals).toHaveLength(0);
    expect(onDone).not.toHaveBeenCalled();
  });
});
