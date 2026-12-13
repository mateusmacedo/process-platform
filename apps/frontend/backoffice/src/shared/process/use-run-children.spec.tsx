import { render, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { FakeRunApi } from '@/shared/api/run-api-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakeChildActivation, fakeChildRun } from '@/shared/api/run-child-fake';
import type { RunData } from '@/shared/api/run-contract';

import { useRunChildren } from './use-run-children';

const WAITING = fakeRun({ activations: [fakeChildActivation()] });

interface Seen {
  current: readonly RunData[];
}

interface ProbeProps {
  readonly run: RunData | null;
  readonly seen: Seen;
}

/** Chama o hook e deixa o que ele devolveu em `seen`, para o teste conferir. */
function Probe({ run, seen }: Readonly<ProbeProps>) {
  seen.current = useRunChildren({ workspaceId: 'w-1', run });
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

describe('useRunChildren', () => {
  it('lê as filhas da execução quando uma etapa espera uma filha', async () => {
    const runs = fakeRunApi([WAITING, fakeChildRun()]);

    const { seen } = mount(runs, WAITING);

    await waitFor(() => expect(seen.current).toHaveLength(1));
    expect(seen.current[0]?.runId).toBe('run-2');
  });

  it('anda pelas páginas das filhas', async () => {
    const runs = fakeRunApi([
      WAITING,
      fakeChildRun(),
      fakeChildRun({ runId: 'run-3' }),
    ]);
    runs.setPageSize(1);

    const { seen } = mount(runs, WAITING);

    await waitFor(() => expect(seen.current).toHaveLength(2));
  });

  it('não lê nada sem etapa que espere filha, nem sem execução', () => {
    const runs = fakeRunApi([fakeRun()]);
    const listChildren = vi.spyOn(runs, 'listChildren');

    const waiting = mount(runs, fakeRun());
    const none = mount(runs, null);

    expect(waiting.seen.current).toHaveLength(0);
    expect(none.seen.current).toHaveLength(0);
    expect(listChildren).not.toHaveBeenCalled();
  });

  it('fica vazio quando a leitura falha', async () => {
    const runs = fakeRunApi([WAITING, fakeChildRun()]);
    runs.failNext('listChildren', failed({ kind: 'server', status: 500 }));
    const listChildren = vi.spyOn(runs, 'listChildren');

    const { seen } = mount(runs, WAITING);

    await waitFor(() => expect(listChildren).toHaveBeenCalledTimes(1));
    expect(seen.current).toHaveLength(0);
  });

  it('lê de novo a cada leitura nova da execução e esvazia quando a espera acaba', async () => {
    const runs = fakeRunApi([WAITING, fakeChildRun()]);
    const listChildren = vi.spyOn(runs, 'listChildren');
    const { seen, show } = mount(runs, WAITING);
    await waitFor(() => expect(seen.current).toHaveLength(1));

    show({ ...WAITING });
    await waitFor(() => expect(listChildren).toHaveBeenCalledTimes(2));
    show(fakeRun());

    await waitFor(() => expect(seen.current).toHaveLength(0));
  });
});
