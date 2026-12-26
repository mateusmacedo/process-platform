import type { ProcessIssue } from './issues';
import { innerFieldsOf, type StructureField } from './structure-fields';

const LIST_ITEM_MARK = '[]';

export interface FieldAt {
  readonly field: StructureField;
  /** O caminho do campo na estrutura, como `endereco.rua` ou `itens[].preco`. */
  readonly path: string;
}

/** O começo do caminho dos campos de dentro, como o serviço o escreve: `endereco.` no grupo e `itens[].` na lista. */
export function innerPrefix({ field, path }: FieldAt): string {
  return field.type === 'list' ? `${path}${LIST_ITEM_MARK}.` : `${path}.`;
}

interface PathsParams {
  readonly fields: readonly StructureField[];
  readonly prefix: string;
}

function pathsOf({ fields, prefix }: PathsParams): readonly string[] {
  const paths: string[] = [];
  for (const field of fields) {
    const path = `${prefix}${field.name}`;
    paths.push(path);
    paths.push(
      ...pathsOf({
        fields: innerFieldsOf(field),
        prefix: innerPrefix({ field, path }),
      }),
    );
  }
  return paths;
}

interface IssuePathParams {
  readonly issue: ProcessIssue;
  readonly itemId: string;
}

/** O campo a que o problema se refere; o do valor de uma lista (`canais[]`) é do campo da lista. */
function issuePath({ issue, itemId }: IssuePathParams): string | null {
  const prefix = `${itemId}.`;
  if (issue.itemId === undefined || !issue.itemId.startsWith(prefix)) {
    return null;
  }
  const path = issue.itemId.slice(prefix.length);
  return path.endsWith(LIST_ITEM_MARK)
    ? path.slice(0, -LIST_ITEM_MARK.length)
    : path;
}

export interface IssuesPlacement {
  /** Os problemas do item e dos campos dele. */
  readonly issues: readonly ProcessIssue[];
  readonly itemId: string;
  readonly fields: readonly StructureField[];
}

export interface PlacedIssues {
  /** Os problemas de cada campo, pelo caminho dele. */
  readonly byPath: ReadonlyMap<string, readonly ProcessIssue[]>;
  /** Os do próprio item e os de um campo que a estrutura não tem mais. */
  readonly ofItem: readonly ProcessIssue[];
}

/** Separa os problemas do item pelo campo em que cada um aparece, para nenhum sumir nem aparecer duas vezes. */
export function placeIssues(placement: IssuesPlacement): PlacedIssues {
  const { issues, itemId, fields } = placement;
  const paths = new Set(pathsOf({ fields, prefix: '' }));
  const byPath = new Map<string, readonly ProcessIssue[]>();
  const ofItem: ProcessIssue[] = [];
  for (const issue of issues) {
    const path = issuePath({ issue, itemId });
    if (path === null || !paths.has(path)) {
      ofItem.push(issue);
    } else {
      byPath.set(path, [...(byPath.get(path) ?? []), issue]);
    }
  }
  return { byPath, ofItem };
}
