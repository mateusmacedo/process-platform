/**
 * As definições do processo, o que o `Definitions` do BPMN guarda além do desenho: estruturas de dados, erros,
 * escalações, sinais, mensagens e definições de evento reutilizáveis, no formato do membro `declarations` do documento.
 */

import { type Collaboration, isEmptyCollaboration } from './collaboration';
import type { InterfaceDeclaration } from './interfaces';
import type { EndPointDeclaration, ServiceContract } from './service-contracts';

export const TYPE_LANGUAGE = 'https://json-schema.org/draft/2020-12/schema';

export type ItemKind = 'information' | 'physical';

/** O tipo de um campo da estrutura, como a tela o mostra. */
export type PropertyType = 'text' | 'date' | 'choice' | 'number' | 'boolean';

export interface DocumentationEntry {
  readonly text: string;
  readonly textFormat?: string;
}

/** O que todo elemento declarado carrega, o `BaseElement` do BPMN. */
export interface BaseElement {
  readonly id: string;
  readonly documentation?: readonly DocumentationEntry[];
  readonly extensionElements?: Readonly<Record<string, unknown>>;
}

/** Um campo no recorte de JSON Schema do documento. */
export interface SchemaProperty {
  readonly type: 'string' | 'number' | 'boolean';
  readonly title?: string;
  readonly format?: 'date';
  readonly enum?: readonly string[];
  readonly default?: unknown;
}

/** Um grupo de campos: um objeto dentro da estrutura. */
export interface ObjectProperty {
  readonly type: 'object';
  readonly title?: string;
  readonly additionalProperties?: false;
  /** Ausente no grupo que outro cliente gravou sem nenhum campo. */
  readonly properties?: Readonly<Record<string, StructureProperty>>;
  readonly required?: readonly string[];
}

/** O que cada posição de uma lista guarda: um valor simples ou um grupo, sem título nem valor inicial. */
export type ListItemSchema =
  | Pick<SchemaProperty, 'type' | 'format' | 'enum'>
  | Omit<ObjectProperty, 'title'>;

export interface ListProperty {
  readonly type: 'array';
  readonly title?: string;
  readonly items: ListItemSchema;
}

export type StructureProperty = SchemaProperty | ObjectProperty | ListProperty;

export interface ItemStructure {
  readonly $schema?: string;
  readonly type: 'object';
  readonly additionalProperties?: false;
  readonly properties: Readonly<Record<string, StructureProperty>>;
  readonly required?: readonly string[];
}

export interface ItemDefinition extends BaseElement {
  readonly kind?: ItemKind;
  readonly collection?: boolean;
  /** Ausente no item sem estrutura declarada. */
  readonly structure?: ItemStructure;
}

/** O que um evento lança ou captura: erro, escalação, sinal ou mensagem, com a carga opcional. */
export interface EventDeclaration extends BaseElement {
  readonly name: string;
}

interface StructuredDeclaration extends EventDeclaration {
  /** A estrutura da carga que o evento leva. */
  readonly structureRef?: string;
}

export interface ErrorDeclaration extends StructuredDeclaration {
  /** Obrigatório para o erro que um evento lança. */
  readonly errorCode?: string;
}

export interface EscalationDeclaration extends StructuredDeclaration {
  /** Obrigatório para a escalação que um evento lança. */
  readonly escalationCode?: string;
}

export type SignalDeclaration = StructuredDeclaration;

/** A mensagem que um evento ou uma tarefa envia ou espera, casada pelo nome. */
export interface MessageDeclaration extends EventDeclaration {
  /** A estrutura da carga: na Message do BPMN, o atributo se chama `itemRef`. */
  readonly itemRef?: string;
  /** Por quanto tempo a mensagem que ninguém espera fica guardada, em ISO 8601 (`PT24H`); sem ele, não fica. */
  readonly retention?: string;
}

/** A expressão que tira de uma mensagem o valor de uma propriedade de correlação. */
export interface RetrievalExpression extends Omit<BaseElement, 'id'> {
  readonly id?: string;
  readonly messageRef: string;
  /** Lê só a mensagem: `mensagem.<campo>`. */
  readonly messagePath: string;
  /** Sem ela, a expressão está em CEL. */
  readonly language?: string;
}

/** Um dado de negócio que as mensagens levam, tirado de cada uma por uma expressão. */
export interface CorrelationProperty extends BaseElement {
  readonly name?: string;
  /** `text`, `number`, `date`, `boolean` ou o id de uma estrutura; sem ele, serve qualquer valor simples. */
  readonly type?: string;
  readonly retrievalExpressions: readonly RetrievalExpression[];
}

/** As propriedades que, juntas, dizem de qual execução é a mensagem. */
export interface CorrelationKey extends BaseElement {
  readonly name?: string;
  readonly correlationPropertyRefs: readonly string[];
}

/** De qual dado do processo sai o valor de uma propriedade da chave. */
export interface CorrelationPropertyBinding extends Omit<BaseElement, 'id'> {
  readonly id?: string;
  readonly correlationPropertyRef: string;
  /** Lê só os dados do processo principal: `etapas.<bloco>.<dado>`. */
  readonly dataPath: string;
  /** Sem ela, a expressão está em CEL. */
  readonly language?: string;
}

/** A chave que o processo calcula pelos próprios dados, com um vínculo para cada propriedade dela. */
export interface CorrelationSubscription extends BaseElement {
  readonly correlationKeyRef: string;
  readonly bindings: readonly CorrelationPropertyBinding[];
}

export interface ErrorEventDefinition extends BaseElement {
  readonly type: 'error';
  /** Sem erro escolhido, a captura vale para qualquer erro. */
  readonly errorRef?: string;
}

export interface EscalationEventDefinition extends BaseElement {
  readonly type: 'escalation';
  /** Sem escalação escolhida, a captura vale para qualquer escalação. */
  readonly escalationRef?: string;
}

export interface SignalEventDefinition extends BaseElement {
  readonly type: 'signal';
  /** Sem sinal escolhido, a captura vale para qualquer sinal. */
  readonly signalRef?: string;
}

export interface MessageEventDefinition extends BaseElement {
  readonly type: 'message';
  /** Pode faltar só no rascunho: a publicação exige a mensagem no envio e na espera. */
  readonly messageRef?: string;
  /** A operação de serviço que troca a mensagem; sem ela, vale a da plataforma. */
  readonly operationRef?: string;
}

/** Um só entre os três tempos, em ISO 8601 ou numa expressão calculada quando a atividade começa. */
export interface TimerEventDefinition extends BaseElement {
  readonly type: 'timer';
  readonly timeDate?: string;
  readonly timeDuration?: string;
  readonly timeCycle?: string;
  /** O fuso IANA em que se lê o horário sem deslocamento; só no Início, e sem ele vale o UTC. */
  readonly timeZone?: string;
}

/** As definições que referem o que o processo declara; o tempo é escrito no próprio evento. */
export type DeclaredEventDefinition =
  | ErrorEventDefinition
  | EscalationEventDefinition
  | SignalEventDefinition
  | MessageEventDefinition;

/** Encerra o nível em que o Fim está; não refere declaração nem leva dado. */
export interface TerminateEventDefinition extends BaseElement {
  readonly type: 'terminate';
}

export type EventDefinition =
  | DeclaredEventDefinition
  | TimerEventDefinition
  | TerminateEventDefinition;

/** Os tipos com declaração no processo. */
export type EventDefinitionType = DeclaredEventDefinition['type'];

/** Tudo o que um evento captura ou lança: os tipos com declaração, o tempo e o término. */
export type EventTriggerType = EventDefinition['type'];

/** O Fim e o Lançar evento lançam; a borda de uma atividade e a espera capturam. */
export type EventRole = 'throw' | 'catch';

/** O que o serviço aceita como definição de evento num bloco. */
export interface EventCapability {
  readonly role: EventRole;
  readonly types: readonly EventTriggerType[];
}

export interface Declarations {
  readonly itemDefinitions: readonly ItemDefinition[];
  readonly errors: readonly ErrorDeclaration[];
  readonly escalations: readonly EscalationDeclaration[];
  readonly signals: readonly SignalDeclaration[];
  readonly messages: readonly MessageDeclaration[];
  readonly correlationProperties: readonly CorrelationProperty[];
  readonly correlationKeys: readonly CorrelationKey[];
  readonly correlationSubscriptions: readonly CorrelationSubscription[];
  /** As definições de evento reutilizáveis, que os eventos referem por id. */
  readonly eventDefinitions: readonly EventDefinition[];
  /** Com quem o processo conversa; ausente no que não declara participante. */
  readonly collaboration?: Collaboration;
  /** Os serviços que os blocos chamam ou que o processo atende, com as operações de cada um. */
  readonly interfaces: readonly InterfaceDeclaration[];
  /** As interfaces que o próprio processo oferece, pelo id. */
  readonly supportedInterfaceRefs: readonly string[];
  /** As conexões do workspace que servem os serviços importados. */
  readonly endPoints: readonly EndPointDeclaration[];
  /** Os contratos de serviço importados, com o vínculo de cada operação. */
  readonly serviceContracts: readonly ServiceContract[];
}

export const EMPTY_DECLARATIONS: Declarations = {
  itemDefinitions: [],
  errors: [],
  escalations: [],
  signals: [],
  messages: [],
  correlationProperties: [],
  correlationKeys: [],
  correlationSubscriptions: [],
  eventDefinitions: [],
  interfaces: [],
  supportedInterfaceRefs: [],
  endPoints: [],
  serviceContracts: [],
};

export function isEmptyDeclarations(declarations: Declarations): boolean {
  return (
    declarations.itemDefinitions.length === 0 &&
    declarations.errors.length === 0 &&
    declarations.escalations.length === 0 &&
    declarations.signals.length === 0 &&
    declarations.messages.length === 0 &&
    declarations.correlationProperties.length === 0 &&
    declarations.correlationKeys.length === 0 &&
    declarations.correlationSubscriptions.length === 0 &&
    declarations.eventDefinitions.length === 0 &&
    declarations.interfaces.length === 0 &&
    declarations.supportedInterfaceRefs.length === 0 &&
    declarations.endPoints.length === 0 &&
    declarations.serviceContracts.length === 0 &&
    isEmptyCollaboration(declarations.collaboration)
  );
}

/** Um campo da estrutura como a tela o edita, com o nome junto. */
export interface ItemProperty {
  readonly name: string;
  readonly title: string;
  readonly type: PropertyType;
  readonly options: readonly string[];
  readonly required: boolean;
  readonly defaultValue?: unknown;
}

function propertyType(schema: SchemaProperty): PropertyType {
  if (schema.type === 'number') {
    return 'number';
  }
  if (schema.type === 'boolean') {
    return 'boolean';
  }
  if (schema.format === 'date') {
    return 'date';
  }
  return schema.enum === undefined ? 'text' : 'choice';
}

export interface PropertyParams {
  readonly name: string;
  readonly schema: SchemaProperty;
  readonly required: boolean;
}

/** Um campo simples do documento como a tela o edita. */
export function propertyOf(params: PropertyParams): ItemProperty {
  const { name, schema, required } = params;
  return {
    name,
    title: schema.title ?? '',
    type: propertyType(schema),
    options: schema.enum ?? [],
    required,
    defaultValue: schema.default,
  };
}

function schemaType(type: PropertyType): SchemaProperty['type'] {
  if (type === 'number') {
    return 'number';
  }
  return type === 'boolean' ? 'boolean' : 'string';
}

/** Um campo simples da tela no formato do documento. */
export function schemaOf(property: ItemProperty): SchemaProperty {
  const { title, type, options, defaultValue } = property;
  return {
    type: schemaType(type),
    ...(title === '' ? {} : { title }),
    ...(type === 'date' ? { format: 'date' as const } : {}),
    ...(type === 'choice' ? { enum: options } : {}),
    ...(defaultValue === undefined ? {} : { default: defaultValue }),
  };
}

/** O que um evento carrega de definições, como o bloco do canvas as guarda. */
export interface EventCarrier {
  readonly eventDefinitions?: readonly EventDefinition[];
  readonly eventDefinitionRefs?: readonly string[];
}

/** O bloco lança ou captura por definição de evento. */
export function hasEventDefinitions(carrier: EventCarrier): boolean {
  return (
    (carrier.eventDefinitions?.length ?? 0) > 0 ||
    (carrier.eventDefinitionRefs?.length ?? 0) > 0
  );
}

/**
 * As definições do evento na ordem em que valem: as contidas nele e depois as referidas, como o processo as lê; a
 * referência ao que o processo não declara fica de fora.
 */
export function definitionsOf(
  carrier: EventCarrier,
  declarations: Declarations,
): readonly EventDefinition[] {
  const definitions = [...(carrier.eventDefinitions ?? [])];
  for (const ref of carrier.eventDefinitionRefs ?? []) {
    const found = declarations.eventDefinitions.find(
      (definition) => definition.id === ref,
    );
    if (found !== undefined) {
      definitions.push(found);
    }
  }
  return definitions;
}
