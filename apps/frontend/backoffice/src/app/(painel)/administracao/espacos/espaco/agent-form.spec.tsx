import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { failed, succeeded } from '@/shared/api/api-result';

import { accessFailure, DIRECTORY_DETAILS } from '../../access-test-kit';
import {
  type AgentsScenario,
  BUYING_AGENT,
  choose,
  fillAgent,
  mark,
  openAgents,
} from './agents-test-kit';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('id=w-1'),
  useRouter: () => ({ push: vi.fn() }),
}));

async function openNew(scenario: AgentsScenario = {}) {
  const api = await openAgents(scenario);
  fireEvent.click(
    await screen.findByRole('button', { name: 'Cadastrar agente' }),
  );
  await screen.findByRole('dialog');
  return api;
}

async function openEdit(scenario: AgentsScenario = {}) {
  const api = await openAgents({ agents: [BUYING_AGENT], ...scenario });
  fireEvent.click(
    await screen.findByRole('button', {
      name: 'Editar o agente Triagem de Compras',
    }),
  );
  await screen.findByRole('dialog');
  return api;
}

function confirm(label = 'Cadastrar') {
  const dialog = screen.getByRole('dialog');
  fireEvent.click(within(dialog).getByRole('button', { name: label }));
}

function field(label: string): HTMLInputElement {
  return screen.getByLabelText(label) as HTMLInputElement;
}

function box(name: string): HTMLInputElement {
  return screen.getByRole('checkbox', { name }) as HTMLInputElement;
}

function refusal(status: number, code: string, fields: string[] = []) {
  return failed({
    kind: 'invalid',
    status,
    problem: {
      type: code,
      title: 'Recusado pelo serviço',
      status,
      fields: fields.map((name) => ({ name, message: `Campo ${name} ruim` })),
    },
  });
}

describe('agente: cadastro', () => {
  it('mostra o que o perfil faz e só os dados e as ações dele', async () => {
    await openNew();

    choose('Perfil', 'purpose-triage@1');

    expect(
      screen.getByText('Identifica a finalidade de um pedido.'),
    ).toBeTruthy();
    expect(box('Justificativa').checked).toBe(false);
    expect(box('Evidência').disabled).toBe(true);
    expect(box('Entregar o resultado para uma pessoa revisar')).toBeTruthy();
    expect(
      screen.queryByRole('option', { name: 'bia@example.com' }),
    ).toBeNull();
  });

  it('desmarcar a fonte desmarca a citação e explica', async () => {
    await openNew();
    choose('Perfil', 'purpose-triage@1');
    mark('Justificativa');
    mark('Evidência');

    mark('Justificativa');

    expect(box('Evidência').checked).toBe(false);
    expect(screen.getByText(/“Evidência” saiu do que o agente/)).toBeTruthy();
  });

  it('cobra cada campo e leva o foco ao primeiro', async () => {
    const api = await openNew();
    choose('Perfil', 'purpose-triage@1');

    confirm();

    await waitFor(() =>
      expect(document.activeElement).toBe(field('Nome do agente')),
    );
    expect(screen.getByText('Informe o nome do agente.')).toBeTruthy();
    expect(screen.getByText('Marque ao menos uma ação.')).toBeTruthy();
    expect(screen.getByText('Confira os campos marcados.')).toBeTruthy();
    expect(api.createAgent).not.toHaveBeenCalled();

    fireEvent.change(field('Nome do agente'), { target: { value: 'A' } });

    expect(screen.queryByText('Informe o nome do agente.')).toBeNull();
    expect(screen.getByText('Marque ao menos uma ação.')).toBeTruthy();
  });

  it('grava o recorte escolhido e anuncia', async () => {
    const createAgent = vi.fn(async () => succeeded(BUYING_AGENT));
    const api = await openNew({ overrides: { createAgent } });
    fillAgent(' Triagem de Compras ');

    confirm();

    expect(
      await screen.findByText('Agente “Triagem de Compras” cadastrado.'),
    ).toBeTruthy();
    expect(createAgent).toHaveBeenCalledWith(
      expect.objectContaining({
        workspaceId: 'w-1',
        registration: {
          name: 'Triagem de Compras',
          supervisorId: 'p-ana',
          profile: { name: 'purpose-triage', version: 1 },
          provider: 'openai',
          reads: ['justification'],
          writes: ['purpose', 'evidence'],
          actions: ['complete'],
        },
      }),
    );
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.agents).toHaveBeenCalledTimes(2);
  });

  it('o nome repetido fica no campo, com o texto de agente', async () => {
    const createAgent = vi.fn(async () => refusal(409, 'agent_name_taken'));
    await openNew({ overrides: { createAgent } });
    fillAgent('Repetido');

    confirm();

    expect(
      await screen.findByText(
        'Já existe outro agente neste espaço com esse nome.',
      ),
    ).toBeTruthy();
    expect(screen.queryByText(/grupo, cargo ou unidade do mesmo/)).toBeNull();
    expect(field('Nome do agente').value).toBe('Repetido');
    expect(document.activeElement).toBe(field('Nome do agente'));
  });

  it('o campo que o serviço recusa é marcado, e o espaço é relido', async () => {
    const createAgent = vi.fn(async () =>
      refusal(400, 'invalid_input', ['supervisorId', 'outro']),
    );
    const api = await openNew({ overrides: { createAgent } });
    fillAgent('Novo');

    confirm();

    expect(await screen.findByText('Campo supervisorId ruim')).toBeTruthy();
    expect(screen.getByText('Recusado pelo serviço')).toBeTruthy();
    await waitFor(() => expect(api.workspace).toHaveBeenCalledTimes(2));
    expect(field('Nome do agente').value).toBe('Novo');
  });

  it('cancelar fecha sem gravar', async () => {
    const api = await openNew();

    confirm('Cancelar');

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(api.createAgent).not.toHaveBeenCalled();
  });
});

describe('agente: edição', () => {
  it('abre com o cadastro atual e grava com a revisão lida', async () => {
    const updateAgent = vi.fn(async () => succeeded(BUYING_AGENT));
    await openEdit({ overrides: { updateAgent } });
    await waitFor(() =>
      expect(field('Nome do agente').value).toBe('Triagem de Compras'),
    );
    expect(field('Perfil').value).toBe('purpose-triage@1');

    confirm('Salvar alterações');

    expect(
      await screen.findByText('Agente “Triagem de Compras” alterado.'),
    ).toBeTruthy();
    expect(updateAgent).toHaveBeenCalledWith(
      expect.objectContaining({ agentId: 'ag-1', revision: 3 }),
    );
  });

  it('no conflito, mostra o valor atual e mantém o digitado', async () => {
    const agent = vi
      .fn()
      .mockResolvedValueOnce(succeeded(BUYING_AGENT))
      .mockResolvedValue(
        succeeded({ ...BUYING_AGENT, name: 'De outra', revision: 4 }),
      );
    const updateAgent = vi.fn(async () =>
      accessFailure(412, 'velha', 'precondition_failed'),
    );
    await openEdit({ overrides: { agent, updateAgent } });
    await waitFor(() =>
      expect(field('Nome do agente').value).toBe('Triagem de Compras'),
    );
    fireEvent.change(field('Nome do agente'), { target: { value: 'Meu' } });

    confirm('Salvar alterações');

    expect(
      await screen.findByText(/Valor atual: De outra; perfil/),
    ).toBeTruthy();
    expect(field('Nome do agente').value).toBe('Meu');

    confirm('Salvar alterações');

    await waitFor(() =>
      expect(updateAgent).toHaveBeenLastCalledWith(
        expect.objectContaining({ revision: 4 }),
      ),
    );
  });

  it('a supervisora que saiu aparece como tal e o valor não se troca sozinho', async () => {
    const gone = { ...BUYING_AGENT, supervisorId: 'p-saiu' };
    await openEdit({ agents: [gone], workspace: DIRECTORY_DETAILS });

    await waitFor(() => expect(field('Supervisora').value).toBe('p-saiu'));
    expect(
      screen.getByRole('option', {
        name: 'A supervisora atual (não é membro ativo do espaço)',
      }),
    ).toBeTruthy();
  });

  it('o cadastro que não carrega oferece nova tentativa e não deixa gravar', async () => {
    const agent = vi
      .fn()
      .mockResolvedValueOnce(accessFailure(500, 'x'))
      .mockResolvedValue(succeeded(BUYING_AGENT));
    await openEdit({ overrides: { agent } });
    const dialog = screen.getByRole('dialog');

    const retry = await within(dialog).findByRole('button', {
      name: 'Tentar de novo',
    });
    expect(
      (
        within(dialog).getByRole('button', {
          name: 'Salvar alterações',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
    fireEvent.click(retry);

    await waitFor(() =>
      expect(field('Nome do agente').value).toBe('Triagem de Compras'),
    );
  });
});
