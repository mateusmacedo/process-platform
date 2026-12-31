import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { type AccessApi, createAccessApi } from './access-api';
import { createHttpClient } from './http-client';

const CONTRACT = resolve(
  import.meta.dirname,
  '../../../../../backend/access/openapi/openapi.yaml',
);

const WRITE_METHODS = new Set(['post', 'put', 'patch', 'delete']);

/** As operações que gravam e não se declaram dispensadas da chave, como `POST /workspaces/{id}`. */
function keyedOperations(): readonly string[] {
  const operations: string[] = [];
  let path = '';
  let current: string | null = null;
  for (const line of readFileSync(CONTRACT, 'utf8').split('\n')) {
    const pathLine = /^ {2}(\/\S*):$/.exec(line)?.[1];
    const method = /^ {4}(\w+):$/.exec(line)?.[1];
    if (pathLine) {
      path = pathLine;
    } else if (method && WRITE_METHODS.has(method)) {
      current = `${method.toUpperCase()} ${path}`;
      operations.push(current);
    } else if (/^ {6}x-idempotency-exempt:/.test(line)) {
      operations.splice(operations.indexOf(current ?? ''), 1);
    }
  }
  return operations.sort();
}

const KEY = 'chave-1';
const person = { personId: 'p', idempotencyKey: KEY };
const workspace = { workspaceId: 'w', idempotencyKey: KEY };
const REVISION = 1;
const role = { name: 'Auditor', permissions: [] };
const group = { name: 'Fiscal', members: [] };
const registration = {
  name: 'Triagem',
  supervisorId: 'p',
  profile: { name: 'purpose-triage', version: 1 },
  provider: 'openai' as const,
  reads: ['justification'],
  writes: ['purpose'],
  actions: ['complete'],
};

type Write = (api: AccessApi) => Promise<unknown>;

const WRITES: Readonly<Record<string, Write>> = {
  'POST /people': (api) =>
    api.createPerson({
      email: 'a@example.com',
      name: 'Ana',
      idempotencyKey: KEY,
    }),
  'POST /people/{personId}/deactivation': (api) => api.deactivatePerson(person),
  'POST /people/{personId}/reactivation': (api) => api.reactivatePerson(person),
  'PUT /platform-admins/{personId}': (api) => api.grantPlatformAdmin(person),
  'DELETE /platform-admins/{personId}': (api) =>
    api.revokePlatformAdmin(person),
  'POST /workspaces': (api) =>
    api.createWorkspace({ name: 'Vendas', idempotencyKey: KEY }),
  'PATCH /workspaces/{id}': (api) =>
    api.renameWorkspace({ ...workspace, name: 'Vendas', revision: REVISION }),
  'DELETE /workspaces/{id}': (api) =>
    api.deleteWorkspace({ ...workspace, revision: REVISION }),
  'POST /workspaces/{id}/roles': (api) =>
    api.createRole({ ...workspace, role }),
  'PUT /workspaces/{id}/roles/{roleId}': (api) =>
    api.updateRole({ ...workspace, roleId: 'r', role, revision: REVISION }),
  'DELETE /workspaces/{id}/roles/{roleId}': (api) =>
    api.deleteRole({ ...workspace, roleId: 'r', revision: REVISION }),
  'POST /workspaces/{id}/agents': (api) =>
    api.createAgent({ ...workspace, registration }),
  'PUT /workspaces/{id}/agents/{agentId}': (api) =>
    api.updateAgent({
      ...workspace,
      agentId: 'a',
      registration,
      revision: REVISION,
    }),
  'PUT /workspaces/{id}/agent-operators': (api) =>
    api.changeAgentOperators({
      ...workspace,
      enabled: true,
      revision: REVISION,
    }),
  'POST /workspaces/{id}/groups': (api) =>
    api.createGroup({ ...workspace, kind: 'group', group }),
  'PUT /workspaces/{id}/groups/{groupId}': (api) =>
    api.updateGroup({ ...workspace, groupId: 'g', group, revision: REVISION }),
  'DELETE /workspaces/{id}/groups/{groupId}': (api) =>
    api.deleteGroup({ ...workspace, groupId: 'g', revision: REVISION }),
  'POST /workspaces/{id}/invitations': (api) =>
    api.inviteMember({
      ...workspace,
      email: 'a@example.com',
      name: 'Ana',
      roleId: 'r',
    }),
  'PUT /workspaces/{id}/members/{personId}': (api) =>
    api.assignMember({
      ...workspace,
      personId: 'p',
      roles: [],
      revision: REVISION,
    }),
  'DELETE /workspaces/{id}/members/{personId}': (api) =>
    api.removeMember({ ...workspace, personId: 'p', revision: REVISION }),
  'PUT /workspaces/{id}/members/{personId}/attributes': (api) =>
    api.changeMemberAttributes({
      ...workspace,
      personId: 'p',
      attributes: {},
      revision: REVISION,
    }),
};

/** WHY: a rota do último espaço ainda entra no contrato e não é chamada pela administração. */
const OUTSIDE_THE_ADMINISTRATION = 'PUT /me/recent-workspaces/{id}';

describe('gravações do access: a chave de idempotência', () => {
  it('há uma chamada para cada rota do contrato que pede a chave', () => {
    const contract = keyedOperations().filter(
      (operation) => operation !== OUTSIDE_THE_ADMINISTRATION,
    );

    expect(Object.keys(WRITES).sort()).toEqual(contract);
  });

  it.each(Object.entries(WRITES))('%s leva a chave', async (route, write) => {
    const fetchMock = vi.fn<typeof fetch>(
      async () => new Response(null, { status: 204 }),
    );

    await write(
      createAccessApi(createHttpClient({ baseUrl: '', fetch: fetchMock })),
    );

    const [url, init] = fetchMock.mock.calls[0];
    const sentPath = route.split(' ')[1].replace('{id}', 'w');
    expect(`${init?.method} ${url}`).toBe(
      `${route.split(' ')[0]} /access${sentPath
        .replace('{personId}', 'p')
        .replace('{roleId}', 'r')
        .replace('{groupId}', 'g')
        .replace('{agentId}', 'a')}`,
    );
    expect(new Headers(init?.headers).get('Idempotency-Key')).toBe(KEY);
  });
});
