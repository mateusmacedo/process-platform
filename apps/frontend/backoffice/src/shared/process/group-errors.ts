import type { ProblemField } from '@/shared/api/problem';

/** O que o serviço recusou num grupo, já pela posição da linha na tela. */
export interface GroupErrors {
  /** Por linha e subcampo. */
  readonly cells: ReadonlyMap<number, Readonly<Record<string, string>>>;
  /** Pela linha inteira. */
  readonly rows: ReadonlyMap<number, string>;
  /** As recusas na ordem das linhas, com o texto que as nomeia. */
  readonly list: readonly GroupError[];
}

export interface GroupError {
  readonly name: string;
  readonly position: number;
  /** Vazio quando a recusa é da linha inteira. */
  readonly fieldId: string;
  readonly text: string;
}

export interface ReadGroupErrorsParams {
  readonly groupId: string;
  readonly groupLabel: string;
  readonly subfields: readonly {
    readonly id: string;
    readonly label: string;
  }[];
  /** A posição na tela de cada linha enviada, na ordem do pedido. */
  readonly sentRows: readonly number[];
  readonly refused: readonly ProblemField[];
}

/** Lê os endereços `<grupo>/<linha>/<subcampo>` e `<grupo>/<linha>`, com a linha enviada a partir de 1. */
export function readGroupErrors(params: ReadGroupErrorsParams): GroupErrors {
  const { groupId, groupLabel, subfields, sentRows, refused } = params;
  const cells = new Map<number, Record<string, string>>();
  const rows = new Map<number, string>();
  const list: GroupError[] = [];
  for (const { name, message } of refused) {
    const [group, line, fieldId = ''] = name.split('/');
    const position = sentRows[Number(line) - 1];
    if (group !== groupId || position === undefined) {
      continue;
    }
    const sub = subfields.find((candidate) => candidate.id === fieldId);
    const where = `${groupLabel}, linha ${position + 1}`;
    if (sub === undefined) {
      rows.set(position, message);
    } else {
      cells.set(position, { ...cells.get(position), [fieldId]: message });
    }
    const label = sub === undefined ? where : `${where}, ${sub.label}`;
    list.push({
      name,
      position,
      fieldId: sub?.id ?? '',
      text: `${label}: ${message}`,
    });
  }
  list.sort((first, second) => first.position - second.position);
  return { cells, rows, list };
}
