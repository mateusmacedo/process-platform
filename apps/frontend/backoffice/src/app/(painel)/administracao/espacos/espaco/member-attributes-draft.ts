import type { MemberAttributes } from '@/shared/api/access-contract';

/** Os limites dos atributos de um membro no `access` (`MemberAttributes`). */
export const MAX_ATTRIBUTES = 20;
export const ATTRIBUTE_KEY_MAX_LENGTH = 40;
export const ATTRIBUTE_VALUE_MAX_LENGTH = 200;

/** O formato da chave no `access`, o mesmo das chaves de dado dos processos. */
const KEY_FORMAT = /^[a-z][a-z0-9_]*$/;

/** Uma linha do formulário; `id` é só da tela, para a linha manter a identidade enquanto a chave muda. */
export interface AttributeRow {
  readonly id: number;
  readonly key: string;
  readonly value: string;
}

export interface AttributeProblems {
  readonly key?: string;
  readonly value?: string;
}

export function rowsOf(attributes: MemberAttributes): AttributeRow[] {
  return Object.entries(attributes).map(([key, value], index) => ({
    id: index,
    key,
    value,
  }));
}

/** A linha vazia seguinte, com um `id` que nenhuma outra tem. */
export function emptyRowAfter(rows: readonly AttributeRow[]): AttributeRow {
  let lastId = -1;
  for (const row of rows) {
    lastId = Math.max(lastId, row.id);
  }
  return { id: lastId + 1, key: '', value: '' };
}

export function attributesOf(rows: readonly AttributeRow[]): MemberAttributes {
  const attributes: Record<string, string> = {};
  for (const row of rows) {
    attributes[row.key.trim()] = row.value.trim();
  }
  return attributes;
}

interface KeyCheck {
  readonly row: AttributeRow;
  readonly rows: readonly AttributeRow[];
}

function keyProblem({ row, rows }: KeyCheck): string | undefined {
  const key = row.key.trim();
  if (key === '') {
    return 'Informe a chave.';
  }
  if (!KEY_FORMAT.test(key) || key.length > ATTRIBUTE_KEY_MAX_LENGTH) {
    return `Comece com letra minúscula e use só letras minúsculas sem acento, números e _, até ${ATTRIBUTE_KEY_MAX_LENGTH} caracteres.`;
  }
  const repeated = rows.some(
    (other) => other.id !== row.id && other.key.trim() === key,
  );
  return repeated ? 'Esta chave já está em outro atributo.' : undefined;
}

function valueProblem(row: AttributeRow): string | undefined {
  return row.value.trim() === '' ? 'Informe o valor.' : undefined;
}

/** O que o `access` recusaria em cada linha, pelo `id` dela; a linha certa não aparece. */
export function attributeProblems(
  rows: readonly AttributeRow[],
): ReadonlyMap<number, AttributeProblems> {
  const problems = new Map<number, AttributeProblems>();
  for (const row of rows) {
    const key = keyProblem({ row, rows });
    const value = valueProblem(row);
    if (key !== undefined || value !== undefined) {
      problems.set(row.id, { key, value });
    }
  }
  return problems;
}
