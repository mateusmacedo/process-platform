import { render, waitFor } from '@testing-library/react';

import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import { ProcessProviders } from '@/shared/process/process-providers-test-kit';

import { useNewerVersion } from './use-newer-version';

interface ProbeProps {
  readonly version: number;
  readonly onRead: (newer: number | undefined) => void;
}

function Probe({ version, onRead }: Readonly<ProbeProps>) {
  onRead(useNewerVersion({ run: { definitionId: 'p-1', version } }));
  return null;
}

function renderNewer(api: FakeProcessApi, version: number) {
  let seen: number | undefined;
  render(
    <ProcessProviders processes={api}>
      <Probe
        version={version}
        onRead={(newer) => {
          seen = newer;
        }}
      />
    </ProcessProviders>,
  );
  return () => seen;
}

describe('useNewerVersion', () => {
  it('devolve a última versão ativa quando é mais nova que a da execução', async () => {
    const api = fakeProcessApi([
      { id: 'p-1', name: 'Atendimento', versions: [{}, {}, {}] },
    ]);

    const newer = renderNewer(api, 1);

    await waitFor(() => expect(newer()).toBe(3));
  });

  it('não anuncia a versão mais nova que foi desativada, e sim a ativa anterior', async () => {
    const api = fakeProcessApi([
      {
        id: 'p-1',
        name: 'Atendimento',
        versions: [{}, {}, { active: false }],
      },
    ]);

    const newer = renderNewer(api, 1);

    await waitFor(() => expect(newer()).toBe(2));
  });

  it('não avisa, nem lê as versões, quando a execução já está na última publicada', async () => {
    const api = fakeProcessApi([
      { id: 'p-1', name: 'Atendimento', versions: [{}, {}] },
    ]);

    const newer = renderNewer(api, 2);

    await waitFor(() => expect(api.calls).toContain('listProcesses'));
    expect(newer()).toBeUndefined();
    expect(api.calls.some((call) => call.startsWith('listVersions'))).toBe(
      false,
    );
  });

  it('não avisa quando as mais novas estão desativadas', async () => {
    const api = fakeProcessApi([
      {
        id: 'p-1',
        name: 'Atendimento',
        versions: [{}, { active: false }],
      },
    ]);

    const newer = renderNewer(api, 1);

    await waitFor(() =>
      expect(api.calls.some((call) => call.startsWith('listVersions'))).toBe(
        true,
      ),
    );
    expect(newer()).toBeUndefined();
  });
});
