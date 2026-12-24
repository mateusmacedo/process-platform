/**
 * Os três tipos de definição de evento, erro, escalação e sinal: onde cada um guarda a declaração que refere, como a
 * tela o chama e como as definições de um evento são lidas.
 */
import type {
  Declarations,
  EventCarrier,
  EventDeclaration,
  EventDefinition,
  EventDefinitionType,
  ItemDefinition,
} from './declarations';
import { definitionsOf } from './declarations';

/** A ordem em que a tela oferece os tipos. */
export const EVENT_DEFINITION_TYPES: readonly EventDefinitionType[] = [
  'error',
  'escalation',
  'signal',
];

export type DeclarationListKey = 'errors' | 'escalations' | 'signals';

export type CodeMember = 'errorCode' | 'escalationCode';

export interface EventTypeSpec {
  readonly listKey: DeclarationListKey;
  /** O membro do código na declaração; o sinal é casado pelo nome e não tem código. */
  readonly codeMember?: CodeMember;
  /** A base do nome e do código sugeridos. */
  readonly baseName: string;
  readonly baseCode: string;
  readonly noun: string;
  readonly title: string;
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
};

/** O id da declaração que a definição refere; sem ele, a definição vale para qualquer uma do tipo. */
export function definitionRef(definition: EventDefinition): string | undefined {
  if (definition.type === 'error') {
    return definition.errorRef;
  }
  if (definition.type === 'escalation') {
    return definition.escalationRef;
  }
  return definition.signalRef;
}

export function withDefinitionRef(
  definition: EventDefinition,
  ref: string | undefined,
): EventDefinition {
  const member = `${definition.type}Ref`;
  const rest = Object.fromEntries(
    Object.entries(definition).filter(([name]) => name !== member),
  );
  const chosen = ref === undefined ? rest : { ...rest, [member]: ref };
  return chosen as unknown as EventDefinition;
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
  const ref = definitionRef(definition);
  return declaredOfType(declarations, definition.type).find(
    (declaration) => declaration.id === ref,
  );
}

/** A estrutura da carga que a definição leva, quando a declaração dela tem uma. */
export function structureOf(
  definition: EventDefinition,
  declarations: Declarations,
): ItemDefinition | undefined {
  const declaration = declarationOf(definition, declarations);
  return declarations.itemDefinitions.find(
    (item) => item.id === declaration?.structureRef,
  );
}

/** O nome do que a definição refere como a tela o mostra. */
export function definitionName(
  definition: EventDefinition,
  declarations: Declarations,
): string {
  const spec = EVENT_TYPE_SPECS[definition.type];
  if (definitionRef(definition) === undefined) {
    return spec.anyText;
  }
  const declaration = declarationOf(definition, declarations);
  if (declaration === undefined) {
    return spec.missingName;
  }
  return declaration.name.trim() === '' ? spec.unnamedName : declaration.name;
}

/** O tipo único das definições do evento; `undefined` sem definição ou com tipos diferentes. */
export function uniformType(
  definitions: readonly EventDefinition[],
): EventDefinitionType | undefined {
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
  const definitions = definitionsOf(carrier, declarations);
  return EVENT_DEFINITION_TYPES.flatMap((type) => {
    const names = definitions
      .filter((definition) => definition.type === type)
      .map((definition) => definitionName(definition, declarations));
    return names.length === 0
      ? []
      : [`${EVENT_TYPE_SPECS[type].title}: ${names.join(', ')}`];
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
