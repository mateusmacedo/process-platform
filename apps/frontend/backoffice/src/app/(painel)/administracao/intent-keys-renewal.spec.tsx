import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
} from '@testing-library/react';

import { succeeded } from '@/shared/api/api-result';

import {
  AdminProviders,
  DIRECTORY_DETAILS,
  fakeAccessApi,
  sessionWith,
} from './access-test-kit';
import { WorkspaceScreen } from './espacos/espaco/workspace-screen';
import { WorkspacesScreen } from './espacos/workspaces-screen';
import { ANA, DORA } from './pessoas/people-test-kit';
import { PersonActions } from './pessoas/person-actions';
import { PersonActivation } from './pessoas/person-activation';
import { PersonCreateForm } from './pessoas/person-create-form';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('id=w-1'),
  useRouter: () => ({ push: () => undefined }),
}));

const CAIO = {
  id: 'p-caio',
  name: 'Caio',
  email: 'caio@example.com',
  active: true,
};

const EVERYTHING = {
  ...DIRECTORY_DETAILS,
  permissions: ['workspace:manage', 'members:manage', 'roles:manage'],
};

const onDone = () => undefined;

interface SentCommand {
  readonly idempotencyKey: string;
}

/** Uma ação de uma tela que continua aberta depois de gravar. */
interface Scenario {
  /** Preenche, se for o caso, e devolve o botão que confirma. */
  readonly ready: () => Promise<HTMLElement>;
  /** Espera a tela terminar de tratar o sucesso. */
  readonly settled: () => Promise<void>;
  readonly sentKeys: () => readonly string[];
}

interface Setup {
  readonly title: string;
  readonly open: (answer: Answer) => Scenario;
}

type Answer = () => Promise<never> | undefined;

/** O comando do falso, com as chaves que recebeu; `answer` troca a resposta dele. */
function commandSpy<C extends SentCommand, R>(
  command: (sent: C) => Promise<R>,
  answer: Answer,
) {
  const send = vi.fn((sent: C): Promise<R> => answer() ?? command(sent));
  const sentKeys = () => send.mock.calls.map(([sent]) => sent.idempotencyKey);
  return { send, sentKeys };
}

function type(label: string, value: string): void {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
}

function button(name: string | RegExp): HTMLElement {
  return screen.getByRole('button', { name });
}

async function enabled(name: string | RegExp): Promise<void> {
  await waitFor(() =>
    expect(button(name).hasAttribute('disabled')).toBe(false),
  );
}

async function emptied(label: string): Promise<void> {
  await waitFor(() =>
    expect((screen.getByLabelText(label) as HTMLInputElement).value).toBe(''),
  );
}

function openPersonCreation(answer: Answer): Scenario {
  const { send, sentKeys } = commandSpy(fakeAccessApi().createPerson, answer);
  const api = fakeAccessApi({
    createPerson: send,
  });
  render(
    <AdminProviders>
      <PersonCreateForm api={api} onCreated={onDone} />
    </AdminProviders>,
  );
  return {
    ready: async () => {
      type('E-mail', 'bia@example.com');
      type('Nome', 'Bia');
      return button(/Criar pessoa|Criando/);
    },
    settled: () => emptied('E-mail'),
    sentKeys,
  };
}

function openWorkspaceCreation(answer: Answer): Scenario {
  const { send, sentKeys } = commandSpy(
    fakeAccessApi().createWorkspace,
    answer,
  );
  const api = fakeAccessApi({
    createWorkspace: send,
  });
  render(
    <AdminProviders session={sessionWith({ platformAdmin: true })}>
      <WorkspacesScreen api={api} />
    </AdminProviders>,
  );
  return {
    ready: async () => {
      type('Novo espaço de trabalho', 'Vendas');
      return button(/^Cria/);
    },
    settled: () => emptied('Novo espaço de trabalho'),
    sentKeys,
  };
}

function openMemberInclusion(answer: Answer): Scenario {
  const { send, sentKeys } = commandSpy(fakeAccessApi().assignMember, answer);
  const api = fakeAccessApi({
    assignMember: send,
    workspace: vi.fn(async () => succeeded(EVERYTHING)),
    searchPeople: vi.fn(async () =>
      succeeded({ items: [CAIO], nextCursor: null }),
    ),
  });
  render(
    <AdminProviders session={sessionWith()}>
      <WorkspaceScreen api={api} />
    </AdminProviders>,
  );
  const add = /Adicionar ao espaço|Adicionando/;
  return {
    ready: async () => {
      fireEvent.change(
        await screen.findByLabelText('Buscar pessoa por nome ou e-mail'),
        { target: { value: 'caio' } },
      );
      fireEvent.click(button('Buscar'));
      fireEvent.click(await screen.findByRole('button', { name: /Caio/ }));
      fireEvent.click(screen.getByLabelText('Leitor'));
      return button(add);
    },
    settled: () =>
      waitFor(() =>
        expect(screen.queryByRole('button', { name: add })).toBeNull(),
      ),
    sentKeys,
  };
}

function openAdministrationGrant(answer: Answer): Scenario {
  const { send, sentKeys } = commandSpy(
    fakeAccessApi().grantPlatformAdmin,
    answer,
  );
  const api = fakeAccessApi({ grantPlatformAdmin: send });
  render(
    <AdminProviders>
      <PersonActions
        administers={false}
        api={api}
        onChanged={onDone}
        person={ANA}
      />
    </AdminProviders>,
  );
  const grant = 'Conceder a administração da plataforma a Ana';
  return {
    ready: async () => button(grant),
    settled: () => enabled(grant),
    sentKeys,
  };
}

function openReactivation(answer: Answer): Scenario {
  const { send, sentKeys } = commandSpy(
    fakeAccessApi().reactivatePerson,
    answer,
  );
  const api = fakeAccessApi({ reactivatePerson: send });
  render(
    <AdminProviders>
      <PersonActivation api={api} onChanged={onDone} person={DORA} />
    </AdminProviders>,
  );
  return {
    ready: async () => button(/^Reativar/),
    settled: () => enabled(/^Reativar/),
    sentKeys,
  };
}

const SCREENS: readonly Setup[] = [
  { title: 'ao criar a pessoa', open: openPersonCreation },
  { title: 'ao criar o espaço', open: openWorkspaceCreation },
  { title: 'ao incluir um membro', open: openMemberInclusion },
  { title: 'ao conceder a administração', open: openAdministrationGrant },
  { title: 'ao reativar a pessoa', open: openReactivation },
];

const succeeds = () => undefined;
const neverAnswers = () => new Promise<never>(() => undefined);

describe('telas que continuam abertas: o sucesso troca a chave', () => {
  it.each(SCREENS)('$title', async ({ open }) => {
    const scenario = open(succeeds);

    for (const sent of [1, 2]) {
      fireEvent.click(await scenario.ready());
      await waitFor(() => expect(scenario.sentKeys()).toHaveLength(sent));
      await scenario.settled();
    }

    const [first, second] = scenario.sentKeys();
    expect(first).toBeTruthy();
    expect(second).not.toBe(first);
  });
});

describe('dois cliques rápidos no mesmo botão', () => {
  it.each(SCREENS)('$title, sai uma intenção só', async ({ open }) => {
    const scenario = open(neverAnswers);
    const confirm = await scenario.ready();

    act(() => {
      confirm.click();
      confirm.click();
    });

    await waitFor(() => expect(scenario.sentKeys()).not.toHaveLength(0));
    expect(new Set(scenario.sentKeys()).size).toBe(1);
  });
});
