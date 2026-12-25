import type { JsonObject } from './records';

export const CATALOG_INTERFACE = 'catalog.activities.v1';
export const PLATFORM_INTERFACE = 'platform.messages.v1';

/** A atividade como operação: a entrada, a saída e os códigos de falha dela. */
function catalogOperation(activity: JsonObject): JsonObject {
  return {
    id: `${activity.name}.v${activity.version}`,
    name: activity.title,
    input: activity.input,
    output: activity.output,
    errors: activity.failureCodes,
  };
}

/** As interfaces que a plataforma já oferece; a das mensagens vem sem operações, porque as dela são do processo. */
export function embeddedInterfaces(
  activities: readonly JsonObject[],
): readonly JsonObject[] {
  return [
    {
      id: CATALOG_INTERFACE,
      name: 'Atividades do catálogo',
      operations: activities.map(catalogOperation),
    },
    {
      id: PLATFORM_INTERFACE,
      name: 'Mensagens da plataforma',
      operations: [],
    },
  ];
}
