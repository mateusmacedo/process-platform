import type { BlockData, Graph } from '../../model/blocks';
import {
  type ActivityResult,
  type OfferedData,
  type OfferedStep,
  offeredSteps,
} from '../../model/data-catalog';
import type { Declarations } from '../../model/declarations';

/** O que a montagem precisa do catálogo de atividades do espaço. */
export interface ActivitySource {
  /** O que muda no bloco ao escolher a atividade; `undefined` quando o catálogo não a tem. */
  readonly switchTo: (
    data: BlockData,
    activityType: string,
  ) => Partial<BlockData> | undefined;
  /** O tipo da entrada da atividade; `undefined` quando ela não é conhecida. */
  readonly inputType: (
    activityType: string | undefined,
    key: string,
  ) => string | undefined;
}

/** De onde vêm os tipos dos dados que não são campo de formulário. */
export interface DataSources {
  readonly activityResult?: ActivityResult;
  readonly activities?: ActivitySource;
  readonly declarations?: Declarations;
}

export interface DataSearch extends DataSources {
  readonly graph: Graph;
  readonly nodeId: string;
  /** A chave do dado ou o id do campo. */
  readonly dataKey: string;
}

export interface FoundData {
  /** A etapa pela qual a expressão lê: a do bloco ou a da captura de um evento ou mensagem. */
  readonly step: OfferedStep;
  /** Ausente quando o bloco não oferece o dado citado. */
  readonly data?: OfferedData;
}

/** `undefined` quando o bloco não oferece dado nenhum. */
export function findOffered({
  graph,
  nodeId,
  dataKey,
  activityResult,
  declarations,
}: DataSearch): FoundData | undefined {
  const steps = offeredSteps({ graph, activityResult, declarations }).filter(
    (step) => step.nodeId === nodeId,
  );
  for (const step of steps) {
    const data = step.data.find(
      (item) => item.key === dataKey || item.fieldId === dataKey,
    );
    if (data !== undefined) {
      return { step, data };
    }
  }
  const [step] = steps;
  return step === undefined ? undefined : { step };
}
