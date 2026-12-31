import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { workspaceRoot } from '@nx/devkit';

import { requireRevision } from '../revisions';
import { ServiceRefusal } from '../service-refusal';
import type { ServiceHandlers, ServiceRequest } from '../service-types';
import type { WorkspaceRecord } from './access-records';
import type { AccessWorld } from './access-world';
import type {
  AgentFields,
  AgentRecord,
  SupervisorStatus,
} from './agent-registry';

const OK = 200;
const CREATED = 201;
const FORBIDDEN = 403;

type AccessRequest = ServiceRequest<AccessWorld>;

interface PublishedProfile {
  readonly name: string;
  readonly version: number;
  readonly title: string;
  readonly instructions?: unknown;
  readonly returnReasons?: unknown;
}

const PROFILE_FILE = join(
  workspaceRoot,
  'packages',
  'contracts',
  'agent-profiles',
  'purpose-triage.v1.json',
);

/** WHY: o catálogo publicado é a fonte; as instruções e os motivos de devolução não saem na rota. */
function publishedProfiles(): readonly PublishedProfile[] {
  const published = JSON.parse(
    readFileSync(PROFILE_FILE, 'utf8'),
  ) as PublishedProfile;
  const { instructions, returnReasons, ...shown } = published;
  return [shown];
}

interface Supervision {
  readonly world: AccessWorld;
  readonly workspace: WorkspaceRecord;
  readonly supervisorId: string;
}

function supervisorStatusOf({
  world,
  workspace,
  supervisorId,
}: Supervision): SupervisorStatus {
  const member = workspace.members.find((one) => one.personId === supervisorId);
  if (member === undefined) {
    return 'absent';
  }
  if (world.findPerson(supervisorId)?.active === false) {
    return 'inactive';
  }
  return member.status;
}

interface Shown {
  readonly world: AccessWorld;
  readonly workspace: WorkspaceRecord;
  readonly agent: AgentRecord;
}

function recordOf({ world, workspace, agent }: Shown) {
  const { supervisorId } = agent;
  const supervision = { world, workspace, supervisorId };
  return { ...agent, supervisorStatus: supervisorStatusOf(supervision) };
}

function summaryOf(shown: Shown) {
  const { supervisorId, provider, revision, ...summary } = recordOf(shown);
  return summary;
}

interface AgentBody {
  readonly name: string;
  readonly supervisorId: string;
  readonly provider: string;
  readonly profile: { readonly name: string; readonly version: number };
  readonly reads: readonly string[];
  readonly writes: readonly string[];
  readonly actions: readonly string[];
}

function fieldsOf(body: unknown): AgentFields {
  const { profile, name, ...rest } = body as AgentBody;
  const published = publishedProfiles().find(
    (one) => one.name === profile.name && one.version === profile.version,
  );
  const title = published?.title ?? profile.name;
  return { ...rest, name: name.trim(), profile: { ...profile, title } };
}

/** Como o `access`, o cadastro completo e as gravações pedem `workspace:manage`. */
function managed({ world, params }: AccessRequest): WorkspaceRecord {
  const workspace = world.workspace(params.id);
  if (!workspace.permissions.includes('workspace:manage')) {
    throw new ServiceRefusal({
      status: FORBIDDEN,
      code: 'forbidden',
      message: 'Só quem administra o espaço faz isso',
    });
  }
  return workspace;
}

function listProfiles() {
  return { status: OK, body: { items: publishedProfiles() } };
}

function listAgents({ world, params }: AccessRequest) {
  const workspace = world.workspace(params.id);
  const items = world.agents
    .list(workspace.id)
    .map((agent) => summaryOf({ world, workspace, agent }));
  return { status: OK, body: { items } };
}

interface Answered extends Shown {
  readonly status: number;
}

function answered({ status, ...shown }: Answered) {
  const { revision } = shown.agent;
  return { status, body: recordOf(shown), revision };
}

function createAgent(request: AccessRequest) {
  const workspace = managed(request);
  const { world } = request;
  const fields = fieldsOf(request.body);
  const { supervisorId } = fields;
  const supervision = supervisorStatusOf({ world, workspace, supervisorId });
  const agent = world.agents.create({ workspace, fields, supervision });
  return answered({ status: CREATED, world, workspace, agent });
}

function viewAgent(request: AccessRequest) {
  const workspace = managed(request);
  const { world, params } = request;
  const agent = world.agents.find(workspace.id, params.agentId);
  return answered({ status: OK, world, workspace, agent });
}

function updateAgent(request: AccessRequest) {
  const workspace = managed(request);
  const { world, params, ifMatch } = request;
  const { agentId } = params;
  const current = world.agents.find(workspace.id, agentId);
  requireRevision({ ifMatch, current: current.revision });
  const fields = fieldsOf(request.body);
  const { supervisorId } = fields;
  const supervision = supervisorStatusOf({ world, workspace, supervisorId });
  const edit = { workspace, fields, supervision, agentId };
  const agent = world.agents.update(edit);
  return answered({ status: OK, world, workspace, agent });
}

function viewSwitch({ world, params }: AccessRequest) {
  const settings = world.agents.switchOf(world.workspace(params.id).id);
  return { status: OK, body: settings, revision: settings.revision };
}

function changeSwitch(request: AccessRequest) {
  const { id } = managed(request);
  const { world, ifMatch, body } = request;
  requireRevision({ ifMatch, current: world.agents.switchOf(id).revision });
  const { enabled } = body as { readonly enabled: boolean };
  const settings = world.agents.changeSwitch(id, enabled);
  return { status: OK, body: settings, revision: settings.revision };
}

export const AGENT_HANDLERS: ServiceHandlers<AccessWorld> = {
  'get /agent-profiles': listProfiles,
  'get /workspaces/{id}/agents': listAgents,
  'post /workspaces/{id}/agents': createAgent,
  'get /workspaces/{id}/agents/{agentId}': viewAgent,
  'put /workspaces/{id}/agents/{agentId}': updateAgent,
  'get /workspaces/{id}/agent-operators': viewSwitch,
  'put /workspaces/{id}/agent-operators': changeSwitch,
};
