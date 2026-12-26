/**
 * Os quatro tipos de definição de evento com declaração, erro, escalação, sinal e mensagem, e os dois escritos no
 * próprio evento, o tempo e o término: onde cada um guarda a declaração que refere, como a tela o chama e como as
 * definições de um evento são lidas.
 */
import type {
  Declarations,
  DeclaredEventDefinition,
  EventCarrier,
  EventDeclaration,
  EventDefinition,
  EventDefinitionType,
  EventTriggerType,
  ItemDefinition,
} from './declarations';
import { definitionsOf } from './declarations';
import { operationAfterMessage } from './operation-refs';
import { timerText } from './timer-definition';

/** A ordem em que a tela oferece os tipos com declaração. */
export const EVENT_DEFINITION_TYPES: readonly EventDefinitionType[] = [
  'error',
  'escalation',
  'signal',
  'message',
];

/** A ordem em que a tela oferece os gatilhos de um evento. */
export const EVENT_TRIGGER_TYPES: readonly EventTriggerType[] = [
  ...EVENT_DEFINITION_TYPES,
  'timer',
  'terminate',
];

export type DeclarationListKey =
  | 'errors'
  | 'escalations'
  | 'signals'
  | 'messages';

export type CodeMember = 'errorCode' | 'escalationCode';

/** O membro da estrutura da carga na declaração: na mensagem ele é o `itemRef`. */
export type StructureMember = 'structureRef' | 'itemRef';

export interface EventTypeSpec {
  readonly listKey: DeclarationListKey;
  readonly structureMember: StructureMember;
  /** O membro do código na declaração; o sinal e a mensagem são casados pelo nome e não têm código. */
  readonly codeMember?: CodeMember;
  /** A base do nome e do código sugeridos. */
  readonly baseName: string;
  readonly baseCode: string;
  readonly noun: string;
  readonly title: string;
  /** Sem escolha, a captura vale para qualquer um; a mensagem não tem essa captura, e o texto diz o que falta. */
  readonly anyText: string;
  readonly anyOption: string;
  readonly chooseOption: string;
  readonly missingName: string;
  readonly missingOption: string;
  readonly unnamedName: string;
  readonly unnamedOption: string;
  readonly createButton: string;
  readonly draftLegend: string;
  readonly draftNameLabel: string;
  readonly removeButton: string;
  readonly addButton: string;
  /** "o erro", "a escalação": para os rótulos das ações. */
  readonly article: 'o' | 'a';
}

export const EVENT_TYPE_SPECS: Readonly<
  Record<EventDefinitionType, EventTypeSpec>
> = {
  error: {
    listKey: 'errors',
    structureMember: 'structureRef',
    codeMember: 'errorCode',
    baseName: 'erro',
    baseCode: 'ERRO',
    noun: 'erro',
    title: 'Erro',
    anyText: 'qualquer erro',
    anyOption: 'Qualquer erro',
    chooseOption: 'Escolha o erro',
    missingName: 'erro que não existe',
    missingOption: 'Erro que não existe',
    unnamedName: 'erro sem nome',
    unnamedOption: 'Erro sem nome',
    createButton: 'Novo erro',
    draftLegend: 'Erro novo',
    draftNameLabel: 'Nome do erro novo',
    removeButton: 'Remover erro',
    addButton: 'Adicionar erro',
    article: 'o',
  },
  escalation: {
    listKey: 'escalations',
    structureMember: 'structureRef',
    codeMember: 'escalationCode',
    baseName: 'escalacao',
    baseCode: 'ESCALACAO',
    noun: 'escalação',
    title: 'Escalação',
    anyText: 'qualquer escalação',
    anyOption: 'Qualquer escalação',
    chooseOption: 'Escolha a escalação',
    missingName: 'escalação que não existe',
    missingOption: 'Escalação que não existe',
    unnamedName: 'escalação sem nome',
    unnamedOption: 'Escalação sem nome',
    createButton: 'Nova escalação',
    draftLegend: 'Escalação nova',
    draftNameLabel: 'Nome da escalação nova',
    removeButton: 'Remover escalação',
    addButton: 'Adicionar escalação',
    article: 'a',
  },
  signal: {
    listKey: 'signals',
    structureMember: 'structureRef',
    baseName: 'sinal',
    baseCode: 'SINAL',
    noun: 'sinal',
    title: 'Sinal',
    anyText: 'qualquer sinal',
    anyOption: 'Qualquer sinal',
    chooseOption: 'Escolha o sinal',
    missingName: 'sinal que não existe',
    missingOption: 'Sinal que não existe',
    unnamedName: 'sinal sem nome',
    unnamedOption: 'Sinal sem nome',
    createButton: 'Novo sinal',
    draftLegend: 'Sinal novo',
    draftNameLabel: 'Nome do sinal novo',
    removeButton: 'Remover sinal',
    addButton: 'Adicionar sinal',
    article: 'o',
  },
  message: {
    listKey: 'messages',
    structureMember: 'itemRef',
    baseName: 'mensagem',
    baseCode: 'MENSAGEM',
    noun: 'mensagem',
    title: 'Mensagem',
    anyText: 'mensagem não escolhida',
    anyOption: 'Escolha a mensagem',
    chooseOption: 'Escolha a mensagem',
    missingName: 'mensagem que não existe',
    missingOption: 'Mensagem que não existe',
    unnamedName: 'mensagem sem nome',
    unnamedOption: 'Mensagem sem nome',
    createButton: 'Nova mensagem',
    draftLegend: 'Mensagem nova',
    draftNameLabel: 'Nome da mensagem nova',
    removeButton: 'Remover mensagem',
    addButton: 'Adicionar mensagem',
    article: 'a',
  },
};

/** O que todo gatilho tem na tela, com ou sem declaração no processo. */
export type EventTriggerWords = Pick<
  EventTypeSpec,
  'baseName' | 'noun' | 'title' | 'addButton' | 'article'
>;

const TIMER_WORDS: EventTriggerWords = {
  baseName: 'tempo',
  noun: 'tempo',
  title: 'Tempo',
  addButton: 'Adicionar tempo',
  article: 'o',
};

const TERMINATE_WORDS: EventTriggerWords = {
  baseName: 'termino',
  noun: 'término',
  title: 'Término',
  addButton: 'Encerrar tudo',
  article: 'o',
};

const TRIGGER_WORDS: Readonly<Record<EventTriggerType, EventTriggerWords>> = {
  ...EVENT_TYPE_SPECS,
  timer: TIMER_WORDS,
  terminate: TERMINATE_WORDS,
};

export function triggerWords(type: EventTriggerType): EventTriggerWords {
  return TRIGGER_WORDS[type];
}

/** A definição refere algo que o processo declara; o tempo e o término são escritos no próprio evento. */
export function isDeclared(
  definition: EventDefinition,
): definition is DeclaredEventDefinition {
  return definition.type !== 'timer' && definition.type !== 'terminate';
}

/** O id da declaração que a definição refere; sem ele, a definição vale para qualquer uma do tipo ou falta escolher. */
export function definitionRef(definition: EventDefinition): string | undefined {
  switch (definition.type) {
    case 'timer':
    case 'terminate':
      return undefined;
    case 'error':
      return definition.errorRef;
    case 'escalation':
      return definition.escalationRef;
    case 'signal':
      return definition.signalRef;
    case 'message':
      return definition.messageRef;
  }
}

/** A definição com outra declaração; a operação da plataforma acompanha a mensagem nova. */
export function withDefinitionRef(
  definition: EventDefinition,
  ref: string | undefined,
): EventDefinition {
  if (!isDeclared(definition)) {
    return definition;
  }
  const member = `${definition.type}Ref`;
  const rest = Object.fromEntries(
    Object.entries(definition).filter(
      ([name]) => name !== member && name !== 'operationRef',
    ),
  );
  const chosen = ref === undefined ? rest : { ...rest, [member]: ref };
  const operationRef =
    definition.type === 'message'
      ? operationAfterMessage({ ...definition, messageRef: ref })
      : undefined;
  return (operationRef === undefined
    ? chosen
    : { ...chosen, operationRef }) as unknown as EventDefinition;
}

export function declaredOfType(
  declarations: Declarations,
  type: EventDefinitionType,
): readonly EventDeclaration[] {
  return declarations[EVENT_TYPE_SPECS[type].listKey];
}

export function declarationCode(
  declaration: EventDeclaration,
  type: EventDefinitionType,
): string | undefined {
  const member = EVENT_TYPE_SPECS[type].codeMember;
  if (member === undefined) {
    return undefined;
  }
  return (declaration as Partial<Record<CodeMember, string>>)[member];
}

export function declarationOf(
  definition: EventDefinition,
  declarations: Declarations,
): EventDeclaration | undefined {
  if (!isDeclared(definition)) {
    return undefined;
  }
  const ref = definitionRef(definition);
  return declaredOfType(declarations, definition.type).find(
    (declaration) => declaration.id === ref,
  );
}

/** O id da estrutura da carga da declaração. */
export function structureRefOf(
  declaration: EventDeclaration,
  type: EventDefinitionType,
): string | undefined {
  const member = EVENT_TYPE_SPECS[type].structureMember;
  return (declaration as Partial<Record<StructureMember, string>>)[member];
}

export interface DeclaredStructureParams {
  readonly declaration: EventDeclaration | undefined;
  readonly type: EventDefinitionType;
  readonly declarations: Declarations;
}

/** A estrutura da carga da declaração, quando ela tem uma que o processo declara. */
export function declaredStructure(
  params: DeclaredStructureParams,
): ItemDefinition | undefined {
  const { declaration, type, declarations } = params;
  if (declaration === undefined) {
    return undefined;
  }
  const ref = structureRefOf(declaration, type);
  return declarations.itemDefinitions.find((item) => item.id === ref);
}

export interface MessageStructureParams {
  readonly messageRef: string | undefined;
  readonly declarations: Declarations;
}

/** A estrutura da mensagem que uma tarefa envia ou espera. */
export function messageStructure({
  messageRef,
  declarations,
}: MessageStructureParams): ItemDefinition | undefined {
  const declaration = declarations.messages.find(
    (message) => message.id === messageRef,
  );
  return declaredStructure({ declaration, type: 'message', declarations });
}

/** A estrutura da carga que a definição leva, quando a declaração dela tem uma. */
export function structureOf(
  definition: EventDefinition,
  declarations: Declarations,
): ItemDefinition | undefined {
  if (!isDeclared(definition)) {
    return undefined;
  }
  return declaredStructure({
    declaration: declarationOf(definition, declarations),
    type: definition.type,
    declarations,
  });
}

export interface DeclaredNameParams {
  readonly type: EventDefinitionType;
  /** O id da declaração escolhida. */
  readonly ref: string | undefined;
  readonly declarations: Declarations;
}

/** O nome da declaração escolhida como a tela o mostra. */
export function declaredName(params: DeclaredNameParams): string {
  const { type, ref, declarations } = params;
  const spec = EVENT_TYPE_SPECS[type];
  if (ref === undefined) {
    return spec.anyText;
  }
  const declaration = declaredOfType(declarations, type).find(
    (candidate) => candidate.id === ref,
  );
  if (declaration === undefined) {
    return spec.missingName;
  }
  return declaration.name.trim() === '' ? spec.unnamedName : declaration.name;
}

/** O que o Fim de término faz, em poucas palavras. */
const TERMINATE_TEXT = 'encerra tudo';

/** O nome do que a definição refere, o tempo dela ou o que o término faz, como a tela o mostra. */
export function definitionName(
  definition: EventDefinition,
  declarations: Declarations,
): string {
  if (definition.type === 'timer') {
    return timerText(definition);
  }
  if (definition.type === 'terminate') {
    return TERMINATE_TEXT;
  }
  const ref = definitionRef(definition);
  return declaredName({ type: definition.type, ref, declarations });
}

/** O tipo único das definições do evento; `undefined` sem definição ou com tipos diferentes. */
export function uniformType(
  definitions: readonly EventDefinition[],
): EventTriggerType | undefined {
  const [first, ...others] = definitions;
  if (first === undefined) {
    return undefined;
  }
  return others.every((definition) => definition.type === first.type)
    ? first.type
    : undefined;
}

/** O resumo do bloco: "Erro: Falha", "Escalação: Atraso" ou, com tipos diferentes, um trecho por tipo. */
export function definitionsSummary(
  carrier: EventCarrier,
  declarations: Declarations,
): string {
  return summaryOf(definitionsOf(carrier, declarations), declarations);
}

/** O resumo das definições dadas, um trecho por tipo. */
export function summaryOf(
  definitions: readonly EventDefinition[],
  declarations: Declarations,
): string {
  return EVENT_TRIGGER_TYPES.flatMap((type) => {
    const names = definitions
      .filter((definition) => definition.type === type)
      .map((definition) => definitionName(definition, declarations));
    return names.length === 0
      ? []
      : [`${triggerWords(type).title}: ${names.join(', ')}`];
  }).join('; ');
}

export interface ReusableLabelParams {
  readonly declarations: Declarations;
  readonly definitionId: string;
}

/** Como a tela chama uma definição reutilizável: a posição dela na lista e o que ela pega. */
export function reusableDefinitionLabel({
  declarations,
  definitionId,
}: ReusableLabelParams): string {
  const index = declarations.eventDefinitions.findIndex(
    (definition) => definition.id === definitionId,
  );
  const definition = declarations.eventDefinitions[index];
  if (definition === undefined) {
    return 'Definição que não existe';
  }
  const name = definitionName(definition, declarations);
  return `Definição reutilizável ${index + 1}: ${name}`;
}
