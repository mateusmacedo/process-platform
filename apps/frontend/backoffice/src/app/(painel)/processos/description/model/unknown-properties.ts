import { parseDocument, serializeDocument } from '../../model/draft';

type Members = Readonly<Record<string, unknown>>;

function membersOf(value: unknown): Members {
  return typeof value === 'object' && value !== null ? (value as Members) : {};
}

// WHY: `typeLanguage` é escrito pelo próprio editor, e declarações só com listas vazias somem na gravação.
function isBlank(value: unknown): boolean {
  if (value === null || value === '') {
    return true;
  }
  if (typeof value !== 'object') {
    return false;
  }
  return Object.entries(value).every(
    ([key, member]) => key === 'typeLanguage' || isBlank(member),
  );
}

interface Comparison {
  readonly received: unknown;
  readonly saved: unknown;
  readonly path: string;
}

function lostKeys({ received, saved, path }: Comparison): string[] {
  const kept = membersOf(saved);
  return Object.entries(membersOf(received))
    .filter(([key, value]) => !Object.hasOwn(kept, key) && !isBlank(value))
    .map(([key]) => `${path}.${key}`);
}

interface ItemsComparison extends Comparison {
  readonly inside: (item: Comparison) => string[];
}

function lostInItems({
  received,
  saved,
  path,
  inside,
}: ItemsComparison): string[] {
  const kept = Array.isArray(saved) ? saved : [];
  const items = Array.isArray(received) ? received : [];
  return items.flatMap((item, index) =>
    inside({ received: item, saved: kept[index], path: `${path}[${index}]` }),
  );
}

function lostInData({ received, saved, path }: Comparison): string[] {
  const own = lostKeys({ received, saved, path });
  const process = membersOf(received).process;
  if (process === undefined) {
    return own;
  }
  const inner = lostInGraph({
    received: process,
    saved: membersOf(saved).process,
    path: `${path}.process`,
  });
  return [...own, ...inner];
}

function hasTime(data: Members): boolean {
  const definitions = Array.isArray(data.eventDefinitions)
    ? data.eventDefinitions
    : [];
  return definitions
    .map(membersOf)
    .some(({ timeDate, timeDuration, timeCycle }) =>
      [timeDate, timeDuration, timeCycle].some((time) => time !== undefined),
    );
}

interface Element {
  readonly received: Members;
  readonly saved: Members;
}

// WHY: o leitor passa o tempo do formato anterior para uma definição de evento. Não é perda, a menos que o valor não
// tenha chegado a ela.
function convertedKeys({ received, saved }: Element): readonly string[] {
  const { timerMode, exceptionTrigger } = membersOf(received.data);
  const timeKept = hasTime(membersOf(saved.data));
  if (received.type === 'timer') {
    const knownMode = timerMode === 'duration' || timerMode === 'until';
    return [
      ...(knownMode ? ['timerMode'] : []),
      ...(timeKept ? ['duration', 'until'] : []),
    ];
  }
  if (received.type === 'exception') {
    const knownTrigger =
      exceptionTrigger === 'error' || exceptionTrigger === 'timeout';
    return [
      ...(knownTrigger ? ['exceptionTrigger'] : []),
      ...(timeKept ? ['timeout'] : []),
    ];
  }
  return [];
}

function lostInElement({ received, saved, path }: Comparison): string[] {
  const element = { received: membersOf(received), saved: membersOf(saved) };
  const converted = new Set(
    convertedKeys(element).map((key) => `${path}.data.${key}`),
  );
  const inData = lostInData({
    received: element.received.data,
    saved: element.saved.data,
    path: `${path}.data`,
  });
  return [
    ...lostKeys({ received, saved, path }),
    ...inData.filter((lost) => !converted.has(lost)),
  ];
}

function lostInGraph({ received, saved, path }: Comparison): string[] {
  const lost = lostKeys({ received, saved, path });
  for (const list of ['nodes', 'edges']) {
    const inItems = lostInItems({
      received: membersOf(received)[list],
      saved: membersOf(saved)[list],
      path: `${path}.${list}`,
      inside: lostInElement,
    });
    lost.push(...inItems);
  }
  return lost;
}

/**
 * Os caminhos com valor não vazio que o editor perderia ao regravar o rascunho recebido; compara só nomes de chave.
 * Texto que o editor não lê devolve `['$']`, para o aplicar ficar bloqueado.
 */
export function unknownProperties(text: string): readonly string[] {
  const reading = parseDocument(text);
  if (reading === null) {
    return ['$'];
  }
  const received: unknown = JSON.parse(text);
  const saved: unknown = JSON.parse(serializeDocument(reading.document));
  return [
    ...lostKeys({ received, saved, path: '$' }),
    ...lostInGraph({
      received: membersOf(received).graph,
      saved: membersOf(saved).graph,
      path: '$.graph',
    }),
  ];
}
