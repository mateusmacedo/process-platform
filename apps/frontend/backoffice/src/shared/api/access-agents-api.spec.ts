import { accessErrorMessage, createAccessApi } from './access-api';
import {
  toAgent,
  toAgentOperators,
  toAgentProfiles,
  toAgentSummaries,
} from './agent-contract';
import { failed } from './api-result';
import { createHttpClient } from './http-client';

const SUMMARY = {
  id: 'a-1',
  name: 'Triagem',
  status: 'active',
  supervisorStatus: 'active',
  profile: { name: 'purpose-triage', version: 1, title: 'Triagem' },
  reads: ['justification'],
  writes: ['purpose'],
  actions: ['complete'],
};
const AGENT = {
  ...SUMMARY,
  supervisorId: 'p-1',
  provider: 'openai',
  revision: 2,
};
const DATA = { id: 'purpose', title: 'Finalidade', type: 'text' };
const PROFILE = {
  name: 'purpose-triage',
  version: 1,
  title: 'Triagem',
  reads: [{ ...DATA, id: 'justification', description: 'Texto' }],
  writes: [{ ...DATA, quotedFrom: 'justification' }],
  actions: ['complete'],
};

function answering(body: unknown) {
  const fetchMock = vi.fn<typeof fetch>(
    async () =>
      new Response(JSON.stringify(body), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      }),
  );
  const api = createAccessApi(
    createHttpClient({ baseUrl: '', fetch: fetchMock }),
  );
  return { api, fetchMock };
}

function sentBy(fetchMock: ReturnType<typeof answering>['fetchMock']) {
  const [url, init] = fetchMock.mock.calls[0];
  const headers = new Headers(init?.headers);
  return { url: String(url), ifMatch: headers.get('If-Match') };
}

describe('access: agentes pelo BFF', () => {
  it('lê o catálogo, a lista e o cadastro', async () => {
    const profiles = await answering({ items: [PROFILE] }).api.agentProfiles();
    const listed = await answering({ items: [SUMMARY] }).api.agents('w 1');
    const one = answering(AGENT);
    const agent = await one.api.agent({ workspaceId: 'w-1', agentId: 'a-1' });

    expect(profiles.ok && profiles.value[0].writes[0].quotedFrom).toBe(
      'justification',
    );
    expect(profiles.ok && profiles.value[0].description).toBe('');
    expect(listed.ok && listed.value).toEqual([SUMMARY]);
    expect(agent.ok && agent.value.revision).toBe(2);
    expect(sentBy(one.fetchMock).url).toBe('/access/workspaces/w-1/agents/a-1');
  });

  it('a primeira gravação da chave leva If-Match "0"', async () => {
    const { api, fetchMock } = answering({ enabled: true, revision: 1 });

    await api.changeAgentOperators({
      workspaceId: 'w-1',
      enabled: true,
      revision: 0,
      idempotencyKey: 'k',
    });

    expect(sentBy(fetchMock)).toEqual({
      url: '/access/workspaces/w-1/agent-operators',
      ifMatch: '"0"',
    });
  });

  it('resposta fora do formato vira erro', async () => {
    const result = await answering({}).api.agentOperators('w-1');

    expect(result.ok).toBe(false);
  });

  it.each([
    ['sem objeto', null],
    ['sem id', { ...AGENT, id: '' }],
    ['situação desconhecida', { ...AGENT, status: 'x' }],
    ['sem perfil', { ...AGENT, profile: {} }],
    ['supervisão desconhecida', { ...AGENT, supervisorStatus: 'x' }],
    ['versão inválida', { ...AGENT, profile: { name: 'p', title: 't' } }],
    ['sem nome', { ...AGENT, name: '' }],
    ['recorte fora do formato', { ...AGENT, reads: 'x' }],
    ['item vazio no recorte', { ...AGENT, writes: [''] }],
    ['sem supervisora', { ...AGENT, supervisorId: '' }],
    ['fornecedor desconhecido', { ...AGENT, provider: 'x' }],
    ['sem revisão', { ...AGENT, revision: -1 }],
  ])('recusa o agente %s', (_, value) => {
    expect(toAgent(value)).toBeNull();
  });

  it.each([
    ['sem itens', {}],
    ['sem perfil', { items: [{}] }],
    ['dado sem id', { items: [{ ...PROFILE, reads: [{}] }] }],
    ['dado sem título', { items: [{ ...PROFILE, writes: [{ id: 'a' }] }] }],
    ['ação vazia', { items: [{ ...PROFILE, actions: [''] }] }],
  ])('recusa o catálogo %s', (_, value) => {
    expect(toAgentProfiles(value)).toBeNull();
  });

  it('recusa lista e chave fora do formato', () => {
    expect(toAgentSummaries(null)).toBeNull();
    expect(toAgentSummaries({ items: [null] })).toBeNull();
    expect(toAgentOperators({ enabled: 'sim', revision: 1 })).toBeNull();
    expect(toAgentOperators({ enabled: true })).toBeNull();
  });

  it('a recusa da supervisora mantém os agentes citados e aponta a aba', () => {
    const title = 'A pessoa supervisiona os agentes: Triagem';
    const { error } = failed({
      kind: 'unexpected',
      status: 409,
      problem: { type: 'supervisor_in_use', title, status: 409 },
    });

    expect(accessErrorMessage(error)).toBe(
      `${title}. Isso se faz na aba Agentes.`,
    );
  });
});
