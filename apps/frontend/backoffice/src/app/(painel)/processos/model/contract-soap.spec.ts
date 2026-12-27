/** Os vínculos SOAP trocam de id e entram na comparação como os HTTP. */
import { compareContract } from './contract-compare';
import { CONTRACT_DECLARATIONS, SOAP_CONTRACT } from './contracts-test-kit';
import { EMPTY_DECLARATIONS } from './declarations';
import { renameProposal } from './proposal-ids';

const [first] = SOAP_CONTRACT.bindings;

describe('contrato SOAP', () => {
  it('troca o id do erro de cada falha', () => {
    const faults =
      first?.transport === 'soap'
        ? [{ errorRef: 'error-1', element: { name: 'Falta' } }]
        : [];
    const proposal = {
      ...EMPTY_DECLARATIONS,
      serviceContracts: [
        {
          ...SOAP_CONTRACT,
          bindings: SOAP_CONTRACT.bindings.map((binding) =>
            binding.transport === 'soap'
              ? { ...binding, soap: { ...binding.soap, faults } }
              : binding,
          ),
        },
      ],
    };

    const renamed = renameProposal({
      proposal,
      ids: new Map([['error-1', 'novo']]),
    });

    const [binding] = renamed.serviceContracts[0]?.bindings ?? [];
    expect(binding?.transport === 'soap' && binding.soap.faults).toEqual([
      { errorRef: 'novo', element: { name: 'Falta' } },
    ]);
  });

  it('diz o que sumiu do arquivo', () => {
    const declarations = {
      ...CONTRACT_DECLARATIONS,
      serviceContracts: [SOAP_CONTRACT],
      interfaces: [
        {
          id: 'i',
          name: 'Saldo',
          implementationRef: SOAP_CONTRACT.id,
          operations: [
            {
              id: 'o',
              name: 'Consultar',
              implementationRef: first?.id,
              inMessageRef: 'm',
              errorRefs: [],
            },
          ],
        },
      ],
    };

    const comparison = compareContract({
      declarations,
      contractId: SOAP_CONTRACT.id,
      proposals: [],
      listed: [],
    });

    expect(comparison.gone).toEqual([
      { sourceKey: first?.sourceKey, name: 'Consultar' },
    ]);
  });
});
