import { fireEvent, render, screen, within } from '@testing-library/react';

import { AdminProviders } from '../access-test-kit';
import {
  accessWithFailingWrites,
  keysSentByRetry,
  SOME_KEY,
} from '../wire-access-test-kit';
import { ANA, DORA } from './people-test-kit';
import { PersonActions } from './person-actions';
import { PersonActivation } from './person-activation';
import { PersonCreateForm } from './person-create-form';

const onDone = () => undefined;

function button(name: string | RegExp): () => HTMLElement {
  return () => screen.getByRole('button', { name });
}

function renderActions(administers: boolean) {
  const wire = accessWithFailingWrites();
  render(
    <AdminProviders>
      <PersonActions
        administers={administers}
        api={wire.api}
        onChanged={onDone}
        person={ANA}
      />
    </AdminProviders>,
  );
  return wire;
}

async function renderActivationDialog(person: typeof ANA, opener: string) {
  const wire = accessWithFailingWrites();
  render(
    <AdminProviders>
      <PersonActivation api={wire.api} onChanged={onDone} person={person} />
    </AdminProviders>,
  );
  fireEvent.click(screen.getByRole('button', { name: opener }));
  const dialog = await screen.findByRole('dialog');
  return { ...wire, dialog };
}

describe('pessoas: a nova tentativa repete a chave', () => {
  it('ao criar a pessoa', async () => {
    const wire = accessWithFailingWrites();
    render(
      <AdminProviders>
        <PersonCreateForm api={wire.api} onCreated={onDone} />
      </AdminProviders>,
    );
    fireEvent.change(screen.getByLabelText('E-mail'), {
      target: { value: 'bia@example.com' },
    });
    fireEvent.change(screen.getByLabelText('Nome'), {
      target: { value: 'Bia' },
    });

    const keys = await keysSentByRetry({
      button: button(/Criar pessoa|Criando/),
      sentKeys: wire.sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao conceder a administração da plataforma', async () => {
    const { sentKeys } = renderActions(false);

    const keys = await keysSentByRetry({
      button: button('Conceder a administração da plataforma a Ana'),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao retirar a administração da plataforma', async () => {
    const { sentKeys } = renderActions(true);
    fireEvent.click(
      screen.getByRole('button', { name: /Retirar a administração/ }),
    );
    const dialog = await screen.findByRole('dialog');

    const keys = await keysSentByRetry({
      button: () => within(dialog).getByRole('button', { name: /^Retira/ }),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao desativar', async () => {
    const { dialog, sentKeys } = await renderActivationDialog(
      ANA,
      'Desativar Ana',
    );

    const keys = await keysSentByRetry({
      button: () => within(dialog).getByRole('button', { name: /^Desativa/ }),
      sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });

  it('ao reativar', async () => {
    const wire = accessWithFailingWrites();
    render(
      <AdminProviders>
        <PersonActivation api={wire.api} onChanged={onDone} person={DORA} />
      </AdminProviders>,
    );
    fireEvent.click(screen.getByRole('button', { name: /^Reativar/ }));
    const dialog = screen.queryByRole('dialog');

    const keys = await keysSentByRetry({
      button: () =>
        dialog
          ? within(dialog).getByRole('button', { name: /^Reativa/ })
          : screen.getByRole('button', { name: /^Reativa/ }),
      sentKeys: wire.sentKeys,
    });
    expect(keys).toEqual([SOME_KEY, keys[0]]);
  });
});
