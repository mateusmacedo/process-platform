import { calculatedKeysOf } from './context-correlation';
import type { CorrelationKeyRecord, JsonObject, RunRecord } from './records';

/** O único formato de expressão que o `run` simulado calcula: a leitura de um campo da mensagem. */
const FIELD_READING = /^mensagem\.(\w+)$/;

function recordsOf(value: unknown): readonly JsonObject[] {
  return Array.isArray(value) ? value : [];
}

/** Uma propriedade da chave e o campo da mensagem de onde o valor dela sai. */
interface KeyPart {
  readonly propertyId: string;
  readonly field: string;
}

interface CarriedKey {
  readonly key: string;
  readonly parts: readonly KeyPart[];
}

interface MessageOf {
  /** O desenho da versão publicada em que a execução corre. */
  readonly document: JsonObject;
  readonly messageName: string;
}

interface PartOf {
  readonly property: JsonObject | undefined;
  readonly messageId: unknown;
}

/** De onde a propriedade sai na mensagem; `null` quando ela não tem expressão para essa mensagem. */
function partOf({ property, messageId }: PartOf): KeyPart | null {
  const expression = recordsOf(property?.retrievalExpressions).find(
    (candidate) => candidate.messageRef === messageId,
  );
  if (property === undefined || expression === undefined) {
    return null;
  }
  const path = String(expression.messagePath);
  const field = FIELD_READING.exec(path)?.[1];
  if (field === undefined) {
    throw new Error(
      `O e2e só calcula a leitura de um campo da mensagem, e não "${path}".`,
    );
  }
  return { propertyId: String(property.id), field };
}

/** As chaves que a mensagem leva: as que têm a expressão dela em todas as propriedades. */
function carriedKeys({
  document,
  messageName,
}: MessageOf): readonly CarriedKey[] {
  const declarations = (document.declarations ?? {}) as JsonObject;
  const properties = recordsOf(declarations.correlationProperties);
  const message = recordsOf(declarations.messages).find(
    (candidate) => candidate.name === messageName,
  );
  const carried: CarriedKey[] = [];
  for (const key of recordsOf(declarations.correlationKeys)) {
    const refs = key.correlationPropertyRefs as readonly string[];
    const parts: KeyPart[] = [];
    for (const ref of refs) {
      const property = properties.find((candidate) => candidate.id === ref);
      const part = partOf({ property, messageId: message?.id });
      if (part !== null) {
        parts.push(part);
      }
    }
    if (parts.length > 0 && parts.length === refs.length) {
      carried.push({ key: String(key.id), parts });
    }
  }
  return carried;
}

/** Por que o motor recusa a mensagem endereçada, como o `run` o grava em `run.message-rejected.v1`. */
export type CorrelationRefusal = 'correlation_mismatch' | 'key_not_extracted';

export type Correlation =
  | { readonly refusal: CorrelationRefusal }
  | {
      readonly refusal: null;
      /** As chaves que as mensagens preencheram, depois desta; a calculada pelos dados do processo não entra. */
      readonly keys: readonly CorrelationKeyRecord[];
      /** Casou ao menos uma chave calculada pelos dados do processo: a mensagem chega a todas as esperas que casarem. */
      readonly byPredicate: boolean;
    };

export interface CorrelatedMessage extends MessageOf {
  readonly run: RunRecord;
  readonly values: JsonObject;
}

interface KeyComparison {
  readonly known: CorrelationKeyRecord;
  readonly read: JsonObject;
}

function differs({ known, read }: KeyComparison): boolean {
  return Object.entries(read).some(
    ([propertyId, value]) => known.values[propertyId] !== value,
  );
}

/**
 * Confere a mensagem com as chaves da execução, como o interpretador: a que não traz o valor de uma chave que leva e a
 * que traz outro valor numa chave preenchida são recusadas; a chave livre ou sem valor fica com o da mensagem, menos a
 * que os dados do processo calculam, que a mensagem nunca preenche.
 */
export function correlate(message: CorrelatedMessage): Correlation {
  const { run, values } = message;
  const keys = new Map<string, CorrelationKeyRecord>();
  for (const known of run.correlationKeys ?? []) {
    keys.set(known.key, known);
  }
  const calculated = calculatedKeysOf(message);
  let diverges = false;
  let byPredicate = false;
  for (const { key, parts } of carriedKeys(message)) {
    const read: Record<string, unknown> = {};
    for (const { propertyId, field } of parts) {
      const value = values[field];
      if (value === undefined || value === null || value === '') {
        return { refusal: 'key_not_extracted' };
      }
      read[propertyId] = value;
    }
    const byData = calculated.find((candidate) => candidate.key === key);
    const known = byData ?? keys.get(key);
    if (known !== undefined && known.missing.length === 0) {
      diverges ||= differs({ known, read });
      byPredicate ||= byData !== undefined;
    } else if (byData === undefined) {
      keys.set(key, { key, values: read, missing: [] });
    }
  }
  return diverges
    ? { refusal: 'correlation_mismatch' }
    : { refusal: null, keys: [...keys.values()], byPredicate };
}
