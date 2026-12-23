import type { FieldRecord, JsonObject } from './records';

/** A única forma de regra que os desenhos do e2e usam: um campo anterior igual a um texto. */
const EQUALS_TEXT = /^formulario\.([A-Za-z_]\w*) == "([^"]*)"$/;

export interface FormAnswers {
  readonly fields: readonly FieldRecord[];
  /** O que a pessoa preencheu, pelo id do campo. */
  readonly values: JsonObject;
}

interface RuleCheck {
  readonly rule: string;
  /** As respostas dos campos visíveis até aqui, pela chave. */
  readonly answers: ReadonlyMap<string, unknown>;
}

function matches({ rule, answers }: RuleCheck): boolean {
  const parts = EQUALS_TEXT.exec(rule);
  if (parts === null) {
    throw new Error(`Regra de exibição fora do que o e2e simula: ${rule}`);
  }
  const [, key, expected] = parts;
  return answers.get(key) === expected;
}

/** Os campos que aparecem com estas respostas, numa passada, como a `process-graph` calcula (ADR 0019). */
export function shownFieldsOf({ fields, values }: FormAnswers): FieldRecord[] {
  const answers = new Map<string, unknown>();
  const shown: FieldRecord[] = [];
  for (const field of fields) {
    const rule = field.visibleWhen;
    if (rule === undefined || matches({ rule, answers })) {
      shown.push(field);
      answers.set(field.key ?? field.id, values[field.id]);
    }
  }
  return shown;
}

/** As respostas sem as dos campos ocultos, que o serviço descarta sem recusar. */
export function shownValuesOf(form: FormAnswers): JsonObject {
  const hidden = new Set(form.fields.map((field) => field.id));
  for (const field of shownFieldsOf(form)) {
    hidden.delete(field.id);
  }
  const entries = Object.entries(form.values);
  return Object.fromEntries(entries.filter(([id]) => !hidden.has(id)));
}
