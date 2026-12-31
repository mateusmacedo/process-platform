/** A rota de tela que não está na lista do painel, como a de um endereço digitado errado. */
export const UNKNOWN_SCREEN_ROUTE = '/desconhecida';

const ID_PLACEHOLDER = '{id}';

/**
 * As palavras fixas dos caminhos das APIs que o painel chama: os prefixos do BFF e os recursos dos contratos.
 *
 * WHY: é uma lista de permissão. O que está fora dela vira `{id}`, então um recurso novo que falte aqui perde o nome no
 * relato, e um identificador nunca sai do navegador, nem o que é escrito só com letras.
 */
const API_WORDS: ReadonlySet<string> = new Set([
  'panel-api',
  'access',
  'auth',
  'session',
  'logout',
  'v1',
  'activity',
  'activity-types',
  'agent-operators',
  'agent-profiles',
  'agents',
  'analyses',
  'archive',
  'assignee',
  'assignments',
  'assistance',
  'attachments',
  'attributes',
  'automation-templates',
  'automations',
  'batches',
  'bindings',
  'blockers',
  'boards',
  'cancel',
  'cancellations',
  'capacity-retries',
  'card-types',
  'cards',
  'changes',
  'check',
  'checklist',
  'children',
  'claims',
  'columns',
  'comments',
  'comparisons',
  'complete',
  'connections',
  'content',
  'convert',
  'copies',
  'current',
  'deactivation',
  'decisions',
  'delegations',
  'deliveries',
  'done-column',
  'draft',
  'due',
  'duplicates',
  'events',
  'explanations',
  'executions',
  'field-checks',
  'fields',
  'files',
  'groups',
  'hide',
  'inbound-integrations',
  'incidents',
  'invitations',
  'labels',
  'links',
  'lock',
  'me',
  'members',
  'messages',
  'migration-batches',
  'migration-plans',
  'moves',
  'node-types',
  'parent',
  'partners',
  'pauses',
  'people',
  'permissions',
  'platform-admins',
  'priority',
  'processes',
  'reactivation',
  'receptions',
  'recent-workspaces',
  'redeliveries',
  'relations',
  'reopen',
  'resolution',
  'resolutions',
  'restore',
  'resumptions',
  'revisions',
  'roles',
  'rules',
  'runs',
  'settings',
  'show',
  'signals',
  'simulations',
  'stop',
  'suggestions',
  'tasks',
  'test-runs',
  'timeline',
  'type',
  'uncheck',
  'unlock',
  'validations',
  'versions',
  'webhooks',
  'wip-limit',
  'workspaces',
]);

/** O modelo da rota de um pedido: o caminho sem a consulta e com `{id}` no lugar de cada identificador. */
export function apiRouteOf(url: string): string {
  const [path] = url.split('?', 1);
  const segments = path.split('/').filter((segment) => segment !== '');
  const modelled = segments.map((segment) =>
    API_WORDS.has(segment) ? segment : ID_PLACEHOLDER,
  );
  return `/${modelled.join('/')}`;
}

/** O modelo da rota da tela: o caminho, quando é uma das telas do painel. */
export function screenRouteOf(
  pathname: string,
  knownRoutes: readonly string[],
): string {
  return knownRoutes.includes(pathname) ? pathname : UNKNOWN_SCREEN_ROUTE;
}
