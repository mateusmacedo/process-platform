import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { readVersionPlan } from '@/shared/process/version-plan';
import { planOfDocument } from './version-plan';
import { documentOf, purchaseGraph } from './workspace-test-kit';

const WORKSPACE_ID = 'w-1';

function seeded() {
  return fakeProcessApi([
    {
      name: 'Compras',
      document: documentOf(purchaseGraph),
      versions: [{}, { document: { version: 2, marca: 'ilegível' } }],
    },
  ]);
}

describe('planOfDocument', () => {
  it('compila o desenho do documento no roteiro que o motor segue', () => {
    const plan = planOfDocument(documentOf(purchaseGraph));

    expect(plan?.startId).toBeTruthy();
    expect(plan?.steps.length).toBeGreaterThan(0);
  });

  it('não compila um documento que o editor não lê', () => {
    expect(planOfDocument({ marca: 'x' })).toBeNull();
  });
});

describe('readVersionPlan com o compilador do editor', () => {
  it('lê a versão do serviço e devolve o roteiro dela', async () => {
    const api = seeded();

    const reading = await readVersionPlan({
      api,
      workspaceId: WORKSPACE_ID,
      processId: 'p-1',
      version: 1,
      planOf: planOfDocument,
    });

    expect(reading.kind).toBe('ready');
    expect(api.calls).toEqual(['readVersion:p-1@1']);
  });

  it('diz que não leu a versão quando o desenho dela não é legível', async () => {
    const reading = await readVersionPlan({
      api: seeded(),
      workspaceId: WORKSPACE_ID,
      processId: 'p-1',
      version: 2,
      planOf: planOfDocument,
    });

    expect(reading).toEqual({
      kind: 'failed',
      message: 'Não foi possível ler essa versão do processo.',
    });
  });

  it('devolve a mensagem do serviço quando a versão não pode ser lida', async () => {
    const api = seeded();
    api.failNext('readVersion', failed({ kind: 'timeout' }));

    const reading = await readVersionPlan({
      api,
      workspaceId: WORKSPACE_ID,
      processId: 'p-1',
      version: 1,
      planOf: planOfDocument,
    });

    expect(reading).toEqual({
      kind: 'failed',
      message: 'O servidor demorou demais para responder. Tente de novo.',
    });
  });
});
