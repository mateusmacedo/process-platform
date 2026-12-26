import type { StepInstance } from './step-instance';
import { isDataItem } from './stored-values';
import { rowText, storedText } from './value-text';

/**
 * A instância como a pessoa lê: "Instância 2 de 3" e, na repetição por lista, o item dela.
 *
 * NOTE: o serviço manda a linha do grupo pela chave de cada subcampo, sem o rótulo dele.
 */
export function stepInstanceText({
  number,
  total,
  item,
}: StepInstance): string {
  const position = `Instância ${number} de ${total}`;
  if (item === undefined) {
    return position;
  }
  return isDataItem(item)
    ? `${position}: ${storedText({ value: item })}`
    : `${position}, ${rowText({ value: item })}`;
}

/** As instâncias na ordem dos números, sem mudar a lista recebida. */
export function byInstanceNumber(
  instances: readonly StepInstance[],
): readonly StepInstance[] {
  return instances.toSorted((left, right) => left.number - right.number);
}
