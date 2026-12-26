import { CButton } from '@coreui/react';

import { declaredInputs } from '../model/declared-inputs';
import { INPUT_ROOT } from '../model/expression-roots';
import { readInputs } from '../model/read-inputs';
import type { ProcessNode } from '../process-graph';
import type { MappingCommands } from './panel-commands';

export interface CalledInputsProps {
  readonly node: ProcessNode;
  readonly commands: Pick<MappingCommands, 'addMapping'>;
}

/** O que a versão chamada lê da chamada, e o botão que põe na lista a entrada que ainda falta mandar. */
export function CalledInputs({ node, commands }: Readonly<CalledInputsProps>) {
  const { called, process } = node.data;
  if (called === undefined || process === undefined) {
    return null;
  }
  const inputs = readInputs(process);
  if (inputs.length === 0) {
    return (
      <p className="small text-body-secondary mb-2">
        {called.name} não lê nenhuma entrada da chamada.
      </p>
    );
  }
  const sent = declaredInputs(node);
  return (
    <div className="mb-3">
      <p className="small fw-semibold mb-1">
        Entradas que {called.name} lê da chamada
      </p>
      <ul className="list-unstyled d-grid gap-1 mb-0">
        {inputs.map((key) => (
          <li
            key={key}
            className="d-flex align-items-center justify-content-between gap-2 small"
          >
            <code>{`${INPUT_ROOT}.${key}`}</code>
            {sent.has(key) ? (
              <span className="text-body-secondary">Na lista</span>
            ) : (
              <CButton
                color="secondary"
                variant="outline"
                size="sm"
                aria-label={`Adicionar a entrada ${key}`}
                onClick={() =>
                  commands.addMapping({
                    nodeId: node.id,
                    list: 'dataInputs',
                    key,
                  })
                }
              >
                Adicionar
              </CButton>
            )}
          </li>
        ))}
      </ul>
    </div>
  );
}
