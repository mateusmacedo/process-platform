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

import { panelApiOf, testSession } from './process-providers-test-kit';
import {
  SignalRegistration,
  useSignalRegistration,
} from './signal-registration';

const WAIT = { activationId: 'token-3', eventName: 'pagamento-confirmado' };

interface ConsumerProps {
  readonly onRender: () => void;
}

function Consumer({ onRender }: Readonly<ConsumerProps>) {
  const register = useSignalRegistration();
  onRender();
  return register === undefined ? (
    <p>Sem registro de sinal</p>
  ) : (
    <button type="button" onClick={() => register(WAIT)}>
      Abrir o registro
    </button>
  );
}

interface ScreenParams {
  readonly enabled: boolean;
  readonly onDone?: (message: string) => void;
  readonly onRender?: () => void;
}

function renderRegistration({
  enabled,
  onDone = vi.fn(),
  onRender = vi.fn(),
}: ScreenParams) {
  const runs = fakeRunApi([fakeRun({ activations: [fakeSignalActivation()] })]);
  const panel = { ...panelApiOf({} as ProcessApi), runs };
  render(
    <SessionProvider value={testSession()}>
      <PanelApiProvider value={panel}>
        <SignalRegistration
          workspaceId="w-1"
          runId="run-1"
          enabled={enabled}
          onDone={onDone}
        >
          <Consumer onRender={onRender} />
        </SignalRegistration>
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { runs, onDone };
}

describe('SignalRegistration', () => {
  it('oferece o registro a quem está dentro e abre a janela da etapa', async () => {
    const { runs, onDone } = renderRegistration({ enabled: true });

    fireEvent.click(screen.getByRole('button', { name: 'Abrir o registro' }));
    const dialog = await screen.findByRole('dialog', {
      name: 'Registrar sinal',
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Registrar sinal' }),
    );

    await waitFor(() => expect(onDone).toHaveBeenCalled());
    expect(runs.signals).toMatchObject([
      { activationId: 'token-3', eventName: 'pagamento-confirmado' },
    ]);
  });

  it('não oferece o registro quando ele não vale agora', () => {
    renderRegistration({ enabled: false });

    expect(screen.getByText('Sem registro de sinal')).toBeTruthy();
  });

  it('abrir a janela não renderiza de novo o que está dentro', async () => {
    const onRender = vi.fn();
    renderRegistration({ enabled: true, onRender });
    const before = onRender.mock.calls.length;

    fireEvent.click(screen.getByRole('button', { name: 'Abrir o registro' }));
    await screen.findByRole('dialog', { name: 'Registrar sinal' });

    expect(onRender).toHaveBeenCalledTimes(before);
  });
});

describe('useSignalRegistration', () => {
  it('sem SignalRegistration por perto, não oferece o registro', () => {
    render(<Consumer onRender={vi.fn()} />);

    expect(screen.getByText('Sem registro de sinal')).toBeTruthy();
  });
});
