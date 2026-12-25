/** As chaves de correlação de uma execução ou de uma simulação como a tela as mostra: o nome e o valor de cada uma. */
import { calendarDate } from '@/shared/process/item-values';
import type { DataEntry } from '@/shared/process/step-marks';
import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import { correlationName, typeStructureRef } from './correlation';
import { bindingRows } from './correlation-subscription-edits';
import {
  type CorrelationKey,
  type CorrelationProperty,
  type Declarations,
  EMPTY_DECLARATIONS,
  propertiesOf,
} from './declarations';
import { calculatedKeyIds } from './message-criterion';

const NO_VALUE_TEXT = '—';

/** A etapa de subprocesso que chamou o processo dono da chave. */
export interface CallingStep {
  readonly stepRef: string;
  readonly name: string;
}

/** O que o serviço diz de uma chave; a que nenhuma mensagem preencheu ainda não aparece. */
export interface KeyReading {
  /** O id da chave nas definições. */
  readonly key: string;
  /** O nome que a trilha da simulação deu à chave de um processo chamado, que não está nas definições deste. */
  readonly name?: string;
  /** A trilha da simulação disse que os dados do processo chamado dão o valor da chave. */
  readonly calculated?: boolean;
  /** Sem ela, a chave é do próprio processo. */
  readonly calledBy?: CallingStep;
  /** O valor de cada propriedade, pelo id dela. */
  readonly values: UnknownRecord;
  /** Os nomes das propriedades que não puderam ser calculadas; preenchida, a chave está sem valor. */
  readonly missing: readonly string[];
}

/**
 * `free` é a chave que nenhuma mensagem preencheu ainda; `without-value`, a que não pôde ser calculada ou, na que sai dos
 * dados do processo, a que ainda não tem o dado.
 */
export type KeySituation = 'filled' | 'free' | 'without-value';

export interface KeyView {
  readonly id: string;
  readonly name: string;
  readonly calledBy?: CallingStep;
  readonly situation: KeySituation;
  /** O valor sai dos dados do processo, pela assinatura da chave, e não de uma mensagem. */
  readonly calculated: boolean;
  readonly entries: readonly DataEntry[];
  /** O que falta para a chave ter valor: a propriedade e, na chave calculada, de onde ela sai. */
  readonly missing: readonly string[];
}

interface SimpleTextParams {
  readonly value: unknown;
  readonly date: boolean;
}

function simpleText({ value, date }: SimpleTextParams): string {
  if (typeof value === 'boolean') {
    return value ? 'Sim' : 'Não';
  }
  if (value === null || value === undefined) {
    return NO_VALUE_TEXT;
  }
  const text = typeof value === 'string' ? value : JSON.stringify(value);
  return date ? (calendarDate(text) ?? text) : text;
}

interface ValueTextParams {
  readonly value: unknown;
  /** A propriedade nas definições; a de um processo chamado não está nelas. */
  readonly property: CorrelationProperty | undefined;
  readonly declarations: Declarations;
}

/** O valor como a pessoa lê; o de uma estrutura traz cada campo com o título dele. */
function valueText({ value, property, declarations }: ValueTextParams): string {
  if (!isRecord(value)) {
    return simpleText({ value, date: property?.type === 'date' });
  }
  const ref = property === undefined ? undefined : typeStructureRef(property);
  const item = declarations.itemDefinitions.find(({ id }) => id === ref);
  const fields = item === undefined ? [] : propertiesOf(item);
  const texts: string[] = [];
  for (const [name, member] of Object.entries(value)) {
    const field = fields.find((candidate) => candidate.name === name);
    const text = simpleText({ value: member, date: field?.type === 'date' });
    texts.push(`${field?.title || name}: ${text}`);
  }
  return texts.join(', ');
}

interface SourcesParams {
  readonly declarations: Declarations;
  readonly key: string;
}

/** De onde sai cada propriedade da chave calculada, pelo nome dela; vazio na chave que uma mensagem preenche. */
function keySources({
  declarations,
  key,
}: SourcesParams): ReadonlyMap<string, string> {
  const sources = new Map<string, string>();
  const subscription = declarations.correlationSubscriptions.find(
    (candidate) => candidate.correlationKeyRef === key,
  );
  if (subscription === undefined || !calculatedKeyIds(declarations).has(key)) {
    return sources;
  }
  for (const { name, binding } of bindingRows({ subscription, declarations })) {
    const origin = binding === undefined ? '' : ` (${binding.dataPath.trim()})`;
    sources.set(name, `${name}${origin}`);
  }
  return sources;
}

interface UnreadViewParams {
  readonly key: CorrelationKey;
  readonly declarations: Declarations;
}

/** A chave que o serviço ainda não trouxe: livre ou, quando sai dos dados do processo, à espera deles. */
function unreadView({ key, declarations }: UnreadViewParams): KeyView {
  const sources = keySources({ declarations, key: key.id });
  const calculated = sources.size > 0;
  return {
    id: key.id,
    name: correlationName(key),
    situation: calculated ? 'without-value' : 'free',
    calculated,
    entries: [],
    missing: [...sources.values()],
  };
}

interface ReadingViewParams {
  readonly reading: KeyReading;
  readonly declarations: Declarations;
}

function readingView({ reading, declarations }: ReadingViewParams): KeyView {
  const { key, calledBy, values, missing } = reading;
  const declared = declarations.correlationKeys.find(({ id }) => id === key);
  const sources = keySources({ declarations, key });
  const entries: DataEntry[] = [];
  for (const [propertyId, value] of Object.entries(values)) {
    const property = declarations.correlationProperties.find(
      ({ id }) => id === propertyId,
    );
    entries.push({
      label: property === undefined ? propertyId : correlationName(property),
      value: valueText({ value, property, declarations }),
    });
  }
  return {
    id: calledBy === undefined ? key : `${calledBy.stepRef}:${key}`,
    name:
      declared === undefined
        ? (reading.name ?? key)
        : correlationName(declared),
    calledBy,
    situation: missing.length === 0 ? 'filled' : 'without-value',
    calculated: reading.calculated === true || sources.size > 0,
    entries,
    missing: missing.map((name) => sources.get(name) ?? name),
  };
}

export interface KeyViewsParams {
  readonly declarations: Declarations;
  readonly readings: readonly KeyReading[];
}

/**
 * As chaves declaradas, na ordem das definições, com a situação de cada uma, e depois as dos processos chamados.
 *
 * NOTE: as definições de um processo chamado não estão no desenho aberto; a chave dele aparece com o que o serviço diz.
 */
export function keyViews(params: KeyViewsParams): readonly KeyView[] {
  const { declarations, readings } = params;
  const views: KeyView[] = [];
  const own = new Map<string, KeyReading>();
  const others: KeyReading[] = [];
  const declared = new Set(declarations.correlationKeys.map(({ id }) => id));
  for (const reading of readings) {
    if (reading.calledBy === undefined && declared.has(reading.key)) {
      own.set(reading.key, reading);
    } else {
      others.push(reading);
    }
  }
  for (const key of declarations.correlationKeys) {
    const reading = own.get(key.id);
    views.push(
      reading === undefined
        ? unreadView({ key, declarations })
        : readingView({ reading, declarations }),
    );
  }
  for (const reading of others) {
    const owner =
      reading.calledBy === undefined ? declarations : EMPTY_DECLARATIONS;
    views.push(readingView({ reading, declarations: owner }));
  }
  return views;
}
