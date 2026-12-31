import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { succeeded } from '@/shared/api/api-result';

import { accessFailure, DIRECTORY_DETAILS } from '../../access-test-kit';
import { BUYING_AGENT, BUYING_SUMMARY, openAgents } from './agents-test-kit';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams('id=w-1'),
  useRouter: () => ({ push: vi.fn() }),
}));

const REGISTER = 'Cadastrar agente';
const SWITCH = 'Ligar os agentes operadores neste espaço';
const READ_ONLY = {
  ...DIRECTORY_DETAILS,
  permissions: ['members:manage'],
};

function saveKey() {
  fireEvent.click(screen.getByRole('button', { name: 'Salvar chave' }));
}

describe('agentes do espaço: estados da lista', () => {
  it('mostra o carregando e, sem agentes, oferece cadastrar', async () => {
    await openAgents();

    expect(screen.getByText('Carregando os agentes…')).toBeTruthy();
    expect(await screen.findByText('Nenhum agente cadastrado.')).toBeTruthy();
    expect(screen.getAllByRole('button', { name: REGISTER })).toHaveLength(1);
  });

  it('na falha, diz o motivo e tenta de novo', async () => {
    const agents = vi
      .fn()
      .mockResolvedValueOnce(accessFailure(500, 'fora do ar'))
      .mockResolvedValue(succeeded([BUYING_SUMMARY]));
    await openAgents({ overrides: { agents } });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(await screen.findByText('Triagem de Compras')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).toBeNull();
  });

  it('a falha do catálogo também vira erro com nova tentativa', async () => {
    const agentProfiles = vi.fn(async () => accessFailure(500, 'sem catálogo'));
    await openAgents({ overrides: { agentProfiles } });

    expect(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    ).toBeTruthy();
  });

  it('lista o agente com o indicador IA, o perfil e o recorte em texto', async () => {
    await openAgents({ agents: [BUYING_AGENT] });

    const list = await screen.findByRole('list', { name: 'Agentes do espaço' });
    expect(within(list).getByText('IA')).toBeTruthy();
    expect(list.textContent).toContain('Ativo');
    expect(list.textContent).toContain('Triagem de finalidade, versão 1');
    expect(list.textContent).toContain('Escreve: Finalidade, Evidência.');
    expect(list.textContent).not.toContain('Atenção');
  });

  it.each([
    ['pending', 'A supervisora ainda não aceitou o convite.'],
    ['inactive', 'A conta da supervisora está desativada.'],
    ['absent', 'A supervisora não participa mais do espaço.'],
  ] as const)('avisa da supervisora em situação %s', async (status, text) => {
    await openAgents({
      agents: [{ ...BUYING_AGENT, supervisorStatus: status }],
    });

    const list = await screen.findByRole('list', { name: 'Agentes do espaço' });
    expect(list.textContent).toContain(`Atenção: ${text} O agente não recebe`);
  });

  it('quem só lê também vê o aviso, sem o nome da supervisora', async () => {
    await openAgents({
      workspace: READ_ONLY,
      agents: [{ ...BUYING_AGENT, supervisorStatus: 'inactive' }],
    });

    const list = await screen.findByRole('list', { name: 'Agentes do espaço' });
    expect(list.textContent).toContain(
      'A conta da supervisora está desativada.',
    );
    expect(list.textContent).not.toContain('ana@');
  });

  it('sem workspace:manage, é só leitura', async () => {
    const api = await openAgents({
      workspace: READ_ONLY,
      agents: [BUYING_AGENT],
    });

    expect(await screen.findByText('Triagem de Compras')).toBeTruthy();
    expect(
      screen.getByText(
        'Você pode ver os agentes deste espaço, mas não cadastrá-los nem alterá-los.',
      ),
    ).toBeTruthy();
    expect(
      screen.getByText(
        'A chave está desligada. Só quem administra o espaço a altera.',
      ),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: REGISTER })).toBeNull();
    expect(
      screen.queryByRole('button', { name: /^Editar o agente/ }),
    ).toBeNull();
    expect(screen.queryByRole('checkbox', { name: SWITCH })).toBeNull();
    expect(api.agent).not.toHaveBeenCalled();
  });
});

describe('agentes do espaço: chave', () => {
  it('liga a chave com a revisão lida e anuncia o resultado', async () => {
    const api = await openAgents();
    fireEvent.click(await screen.findByRole('checkbox', { name: SWITCH }));

    saveKey();

    expect(
      await screen.findByText('Agentes operadores: chave ligada.'),
    ).toBeTruthy();
    expect(api.changeAgentOperators).toHaveBeenCalledWith(
      expect.objectContaining({ enabled: true, revision: 0 }),
    );
  });

  it('desligada com agentes, diz o que acontece com eles', async () => {
    await openAgents({ agents: [BUYING_AGENT] });

    expect(
      await screen.findByText(/O agente cadastrado continua guardado/),
    ).toBeTruthy();
  });

  it('com dois agentes, o aviso vai no plural', async () => {
    await openAgents({
      agents: [BUYING_AGENT, { ...BUYING_AGENT, id: 'ag-2', name: 'Outro' }],
    });

    expect(
      await screen.findByText(/Os 2 agentes cadastrados continuam guardados/),
    ).toBeTruthy();
  });

  it('no conflito, mostra o valor atual e mantém a escolha', async () => {
    const agentOperators = vi
      .fn()
      .mockResolvedValueOnce(succeeded({ enabled: false, revision: 1 }))
      .mockResolvedValue(succeeded({ enabled: false, revision: 2 }));
    const changeAgentOperators = vi.fn(async () =>
      accessFailure(412, 'velha', 'precondition_failed'),
    );
    await openAgents({ overrides: { agentOperators, changeAgentOperators } });
    fireEvent.click(await screen.findByRole('checkbox', { name: SWITCH }));

    saveKey();

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain('Valor atual: chave desligada');
    await waitFor(() => expect(agentOperators).toHaveBeenCalledTimes(2));
    expect(
      (screen.getByRole('checkbox', { name: SWITCH }) as HTMLInputElement)
        .checked,
    ).toBe(true);
  });

  it('a recusa que não é de revisão não relê a chave', async () => {
    const changeAgentOperators = vi.fn(async () =>
      accessFailure(403, 'Só quem administra'),
    );
    const api = await openAgents({ overrides: { changeAgentOperators } });
    fireEvent.click(await screen.findByRole('checkbox', { name: SWITCH }));

    saveKey();

    expect((await screen.findByRole('alert')).textContent).toBe(
      'Só quem administra',
    );
    expect(api.agentOperators).toHaveBeenCalledTimes(1);
  });

  it('a chave que não pôde ser lida oferece nova tentativa', async () => {
    const agentOperators = vi
      .fn()
      .mockResolvedValueOnce(accessFailure(500, 'x'))
      .mockResolvedValue(succeeded({ enabled: true, revision: 1 }));
    await openAgents({ overrides: { agentOperators } });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(
      (
        (await screen.findByRole('checkbox', {
          name: SWITCH,
        })) as HTMLInputElement
      ).checked,
    ).toBe(true);
  });
});
