/** O gatilho que o pedido de ativação de um vínculo descreve, conferido com os Inícios da versão, como o `board` confere. */
import { ServiceRefusal } from '../service-refusal';
import { currentBindings } from './bindings';
import type { ProcessStartRecord } from './execution-port';
import { type RequestBody, refuseInput } from './handler';
import type {
  BindingTriggerRecord,
  BoardRecord,
  CardTypeMatch,
  EventStartRecord,
} from './records';
import type { BoardWorld } from './world';

const UNPROCESSABLE = 422;
const CARD_TYPE_MATCHES: readonly CardTypeMatch[] = [
  'any',
  'default',
  'catalog',
];

export interface TriggerRead {
  readonly world: BoardWorld;
  readonly body: RequestBody;
  /** A chave do vínculo que o pedido ativa. */
  readonly bindingKey: string;
}

interface Refusal {
  /** O campo do pedido que a recusa aponta, com o texto que a tela mostra nele. */
  readonly name: string;
  readonly message: string;
}

function refuseBinding(field: Refusal): never {
  throw new ServiceRefusal({
    status: UNPROCESSABLE,
    code: 'binding_invalid',
    message: 'O vínculo não pode ser ativado: confira os campos recusados.',
    details: { fields: [field] },
  });
}

function versionOf({ body }: TriggerRead): number {
  return Number(body.json.processVersion);
}

function startsOf(read: TriggerRead): readonly ProcessStartRecord[] {
  return read.world.execution.startsOf({
    processId: read.body.requiredText('processId'),
    version: versionOf(read),
  });
}

function isEventStart(start: ProcessStartRecord): start is EventStartRecord {
  return start.kind !== 'none';
}

interface EventUse {
  readonly board: BoardRecord;
  readonly bindingKey: string;
  readonly processId: string;
  readonly messages: readonly string[];
}

function messagesOf(starts: readonly EventStartRecord[]): readonly string[] {
  return starts
    .filter(({ kind }) => kind === 'message')
    .map(({ eventName = '' }) => eventName);
}

/** Os vínculos por evento em uso no workspace, menos o que o pedido ativa. */
function otherEventUses({ world, bindingKey }: TriggerRead): EventUse[] {
  const uses: EventUse[] = [];
  for (const board of world.boards) {
    for (const binding of currentBindings(board)) {
      if (
        binding.trigger.kind === 'event' &&
        binding.bindingKey !== bindingKey
      ) {
        uses.push({
          board,
          bindingKey: binding.bindingKey,
          processId: binding.processId,
          messages: messagesOf(binding.trigger.starts ?? []),
        });
      }
    }
  }
  return uses;
}

/** O processo inicia por evento em um vínculo só, e o nome de uma mensagem inicia um processo só. */
function requireFreeEvents(
  read: TriggerRead,
  starts: readonly EventStartRecord[],
): void {
  const processId = read.body.requiredText('processId');
  const names = messagesOf(starts);
  for (const use of otherEventUses(read)) {
    const where = `o vínculo ${use.bindingKey} do quadro ${use.board.name}`;
    if (use.processId === processId) {
      refuseBinding({
        name: 'processId',
        message: `O processo já inicia por evento: ${where} está ativo.`,
      });
    }
    const taken = names.find((name) => use.messages.includes(name));
    if (taken !== undefined) {
      refuseBinding({
        name: 'processVersion',
        message: `A mensagem ${taken} já inicia outro processo: ${where} a recebe.`,
      });
    }
  }
}

/** WHY: por evento, o card nasce no tipo padrão e pelo Início do evento; o pedido que escolhe um dos dois é inválido. */
function requireNoCardChoice({ body }: TriggerRead): void {
  const match = body.text('cardTypeMatch') ?? 'default';
  const chooses =
    body.text('startNodeId') !== undefined ||
    body.text('cardTypeId') !== undefined ||
    match !== 'default';
  if (chooses) {
    refuseInput(
      'O vínculo por evento não aceita startNodeId, cardTypeId nem outro cardTypeMatch.',
    );
  }
}

function eventTrigger(read: TriggerRead): BindingTriggerRecord {
  requireNoCardChoice(read);
  const starts = startsOf(read).filter(isEventStart);
  if (starts.length === 0) {
    refuseBinding({
      name: 'processVersion',
      message: `A versão ${versionOf(read)} do processo não tem início por evento: publique uma versão nova com ele.`,
    });
  }
  requireFreeEvents(read, starts);
  return {
    kind: 'event',
    columnId: read.body.requiredText('triggerColumnId'),
    cardTypeMatch: 'default',
    cardTypeId: null,
    starts,
  };
}

/** O Início por onde o vínculo por coluna começa precisa existir na versão, não ter gatilho e, sendo vários, ser escolhido. */
function requirePlainStart(read: TriggerRead): void {
  const starts = startsOf(read);
  const plain = starts.filter((start) => !isEventStart(start));
  const chosen = read.body.text('startNodeId');
  const version = versionOf(read);
  if (chosen !== undefined) {
    const found = starts.find(({ nodeId }) => nodeId === chosen);
    if (found === undefined) {
      refuseBinding({
        name: 'startNodeId',
        message: `O início escolhido não existe na versão ${version} do processo.`,
      });
    }
    if (isEventStart(found)) {
      refuseBinding({
        name: 'startNodeId',
        message:
          'O início escolhido começa por evento: escolha um sem gatilho.',
      });
    }
    return;
  }
  if (plain.length > 1) {
    refuseBinding({
      name: 'startNodeId',
      message: `A versão ${version} do processo tem ${plain.length} inícios sem gatilho: escolha por qual deles o vínculo começa.`,
    });
  }
  if (plain.length === 0 && starts.length > 0) {
    refuseBinding({
      name: 'processVersion',
      message: `A versão ${version} do processo só começa por evento: use um vínculo por evento.`,
    });
  }
}

function columnTrigger(read: TriggerRead): BindingTriggerRecord {
  const { body } = read;
  requirePlainStart(read);
  const match = body.text('cardTypeMatch') ?? 'any';
  const startNodeId = body.text('startNodeId');
  return {
    kind: 'column',
    columnId: body.requiredText('triggerColumnId'),
    cardTypeMatch:
      CARD_TYPE_MATCHES.find((candidate) => candidate === match) ?? 'any',
    cardTypeId: body.text('cardTypeId') ?? null,
    ...(startNodeId === undefined ? {} : { startNodeId }),
  };
}

/** WHY: o pedido sem `trigger` vale `column`, como no `board`, que o lê assim de quem ainda não o manda. */
export function triggerOfRequest(read: TriggerRead): BindingTriggerRecord {
  return read.body.text('trigger') === 'event'
    ? eventTrigger(read)
    : columnTrigger(read);
}
