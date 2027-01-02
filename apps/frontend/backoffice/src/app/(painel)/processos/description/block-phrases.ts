import type { ItemOrigin } from './model/materialize';

interface KindWords {
  readonly name: string;
  readonly feminine: boolean;
}

const KIND_WORDS: Readonly<Record<string, KindWords>> = {
  start: { name: 'Início', feminine: false },
  end: { name: 'Fim', feminine: false },
  'human-task': { name: 'Tarefa', feminine: true },
  approval: { name: 'Aprovação', feminine: true },
  decision: { name: 'Decisão', feminine: true },
  'automated-task': { name: 'Tarefa automatizada', feminine: true },
  merge: { name: 'Convergência', feminine: true },
  branch: { name: 'Ramo', feminine: false },
};

const FIELD_WORDS: KindWords = { name: 'Campo', feminine: false };

export function kindName(kind: string): string {
  return (KIND_WORDS[kind] ?? FIELD_WORDS).name;
}

/** "Aprovação Diretoria adicionada": o nome do tipo só entra quando o rótulo não o traz. */
export function addedPhrase({ kind, label }: ItemOrigin): string {
  const { name, feminine } = KIND_WORDS[kind] ?? FIELD_WORDS;
  const named = label.startsWith(name) ? label : `${name} ${label}`;
  return `${named} ${feminine ? 'adicionada' : 'adicionado'}`;
}

const NOT_BLOCKS: ReadonlySet<string> = new Set(['branch']);

export function isBlock({ kind }: ItemOrigin): boolean {
  return kind in KIND_WORDS && !NOT_BLOCKS.has(kind);
}
