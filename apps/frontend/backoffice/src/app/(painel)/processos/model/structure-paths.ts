import type { GroupField, StructureField } from './structure-fields';

/** O nome do campo para a pessoa: o título ou, sem ele, o nome. */
export function fieldTitle({
  title,
  name,
}: Pick<StructureField, 'title' | 'name'>): string {
  return title.trim() || name;
}

/** Um campo da estrutura pelo caminho que as expressões leem, como `cliente.nome`. */
export interface FieldPath {
  readonly path: string;
  /** O nome para a pessoa, com o dos grupos em volta, como "Cliente: Nome". */
  readonly label: string;
  readonly field: StructureField;
}

/**
 * Os campos que uma expressão alcança pelo nome, na ordem da estrutura: cada grupo e, depois dele, os de dentro.
 *
 * NOTE: a lista para o caminho, porque as expressões não leem um item dela pela posição.
 */
export function fieldPaths(
  fields: readonly StructureField[],
): readonly FieldPath[] {
  const paths: FieldPath[] = [];
  for (const field of fields) {
    const label = fieldTitle(field);
    paths.push({ path: field.name, label, field });
    if (field.type === 'group') {
      for (const inner of fieldPaths(field.fields)) {
        paths.push({
          path: `${field.name}.${inner.path}`,
          label: `${label}: ${inner.label}`,
          field: inner.field,
        });
      }
    }
  }
  return paths;
}

/** Um campo sem outros dentro do caminho dele: um valor simples ou uma lista. */
export type LeafField = Exclude<StructureField, GroupField>;

export interface LeafPath extends FieldPath {
  readonly field: LeafField;
}

/** Os caminhos que levam a um valor simples ou a uma lista, sem os dos grupos em volta deles. */
export function leafPaths(
  fields: readonly StructureField[],
): readonly LeafPath[] {
  const leaves: LeafPath[] = [];
  for (const { path, label, field } of fieldPaths(fields)) {
    if (field.type !== 'group') {
      leaves.push({ path, label, field });
    }
  }
  return leaves;
}
