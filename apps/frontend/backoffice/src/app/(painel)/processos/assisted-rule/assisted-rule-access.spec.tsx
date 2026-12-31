import { act, waitFor } from '@testing-library/react';

import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { PROCESS_PERMISSION_NAMES } from '@/shared/process/process-providers-test-kit';

import { body, openWorkspace } from '../description/description-test-kit';
import { mockReactFlow } from '../react-flow-test-setup';
import {
  BRANCH_INPUT,
  DESCRIBE_RULE,
  ruleDocument,
  select,
} from './assisted-rule-test-kit';

const WRITING = ['processes:create', 'processes:update'];
const READ_ONLY = PROCESS_PERMISSION_NAMES.filter(
  (name) => !WRITING.includes(name),
);

interface Access {
  readonly enabled: boolean;
  readonly permissions?: readonly string[];
}

async function openBranch({ enabled, permissions }: Access) {
  const fake = createFakeAssistanceApi();
  if (enabled) {
    fake.enable('w-1');
  }
  const readSettings = vi.fn(fake.readSettings);
  const processes = fakeProcessApi([
    { name: 'Compras', document: ruleDocument() },
  ]);
  await openWorkspace({
    processes,
    permissions,
    assistance: { ...fake, readSettings },
  });
  await select('Alçada');
  await body().findByLabelText(BRANCH_INPUT);
  return readSettings;
}

function command() {
  return body().queryByRole('button', { name: DESCRIBE_RULE });
}

mockReactFlow();

describe('assisted rule access', () => {
  it('hides the command once the switch is read as off', async () => {
    const readSettings = await openBranch({ enabled: false });

    await waitFor(() => expect(readSettings).toHaveBeenCalled());
    await act(async () => {
      await readSettings.mock.results[0]?.value;
    });

    expect(command()).toBeNull();
  });

  it('does not even read the switch for who only reads processes', async () => {
    const readSettings = await openBranch({
      enabled: true,
      permissions: READ_ONLY,
    });

    expect(readSettings).not.toHaveBeenCalled();
    expect(command()).toBeNull();
  });
});
