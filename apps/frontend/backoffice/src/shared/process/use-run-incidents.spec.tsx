import { render, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeRunApi,
  fakeIncidentActivation,
  fakeRun,
  fakeRunApi,
} from '@/shared/api/run-api-fake';
import type { RunData } from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import { fakeIncident } from '@/shared/api/run-incident-fake';

import { useRunIncidents } from './use-run-incidents';

const STOPPED = fakeRun({ activations: [fakeIncidentActivation()] });

interface Seen {
  current: readonly IncidentData[];
}

interface ProbeProps {
  readonly run: RunData | null;
  readonly seen: Seen;
}

/** Chama o hook e deixa o que ele devolveu em `seen`, para o teste conferir. */
function Probe({ run, seen }: Readonly<ProbeProps>) {
  seen.current = useRunIncidents({ workspaceId: 'w-1', run });
  return null;
}

interface Mounted {
  readonly seen: Seen;
  readonly show: (run: RunData | null) => void;
}

function mount(runs: FakeRunApi, run: RunData | null): Mounted {
  const seen: Seen = { current: [] };
  const api = { runs } as unknown as PanelApi;
  const view = render(
    <PanelApiProvider value={api}>
      <Probe run={run} seen={seen} />
    </PanelApiProvider>,
  );
  return {
    seen,
    show: (next) =>
      view.rerender(
        <PanelApiProvider value={api}>
          <Probe run={next} seen={seen} />
        </PanelApiProvider>,
      ),
  };
}

describe('useRunIncidents', () => {
  it('lê só os incidentes abertos da execução, entre os do workspace', async () => {
    const runs = fakeRunApi([STOPPED]);
    runs.putIncident(fakeIncident());
    runs.putIncident(fakeIncident({ incidentId: 'inc-2', runId: 'run-2' }));
    runs.putIncident(fakeIncident({ incidentId: 'inc-3', state: 'resolved' }));

    const { seen } = mount(runs, STOPPED);

    await waitFor(() => expect(seen.current).toHaveLength(1));
    expect(seen.current[0]?.incidentId).toBe('inc-1');
  });

  it('anda pelas páginas até achar os da execução', async () => {
    const runs = fakeRunApi([STOPPED]);
    runs.setPageSize(1);
    runs.putIncident(fakeIncident({ incidentId: 'inc-9', runId: 'run-2' }));
    runs.putIncident(fakeIncident());

    const { seen } = mount(runs, STOPPED);

    await waitFor(() => expect(seen.current).toHaveLength(1));
  });

  it('para na quarta página, para um workspace cheio de incidentes não prender a tela', async () => {
    const runs = fakeRunApi([STOPPED]);
    runs.setPageSize(1);
    for (let index = 0; index < 5; index += 1) {
      runs.putIncident(
        fakeIncident({ incidentId: `other-${index}`, runId: 'run-2' }),
      );
    }
    runs.putIncident(fakeIncident());
    const listIncidents = vi.spyOn(runs, 'listIncidents');

    const { seen } = mount(runs, STOPPED);

    await waitFor(() => expect(listIncidents).toHaveBeenCalledTimes(4));
    expect(seen.current).toHaveLength(0);
  });

  it('não lê nada quando a execução não tem etapa parada nem há execução', () => {
    const runs = fakeRunApi([fakeRun()]);
    const listIncidents = vi.spyOn(runs, 'listIncidents');

    const waiting = mount(runs, fakeRun());
    const none = mount(runs, null);

    expect(waiting.seen.current).toHaveLength(0);
    expect(none.seen.current).toHaveLength(0);
    expect(listIncidents).not.toHaveBeenCalled();
  });

  it('fica vazio quando a leitura falha, e a tela cai na frase geral', async () => {
    const runs = fakeRunApi([STOPPED]);
    runs.putIncident(fakeIncident());
    runs.failNext('listIncidents', failed({ kind: 'server', status: 500 }));
    const listIncidents = vi.spyOn(runs, 'listIncidents');

    const { seen } = mount(runs, STOPPED);

    await waitFor(() => expect(listIncidents).toHaveBeenCalledTimes(1));
    expect(seen.current).toHaveLength(0);
  });

  it('lê de novo quando o conjunto de etapas paradas muda e esvazia quando ele acaba', async () => {
    const runs = fakeRunApi([STOPPED]);
    runs.putIncident(fakeIncident());
    const listIncidents = vi.spyOn(runs, 'listIncidents');
    const { seen, show } = mount(runs, STOPPED);
    await waitFor(() => expect(seen.current).toHaveLength(1));

    show(fakeRun({ activations: [fakeIncidentActivation()] }));
    expect(listIncidents).toHaveBeenCalledTimes(1);
    show(
      fakeRun({
        activations: [fakeIncidentActivation({ incidentId: 'inc-2' })],
      }),
    );
    await waitFor(() => expect(listIncidents).toHaveBeenCalledTimes(2));
    show(fakeRun());

    await waitFor(() => expect(seen.current).toHaveLength(0));
  });
});
