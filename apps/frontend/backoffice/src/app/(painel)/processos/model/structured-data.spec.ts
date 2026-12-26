import { offeredSteps } from './data-catalog';
import { PURCHASE_ITEM } from './item-structure-test-kit';
import { listSources } from './list-sources';
import { repetitionSources } from './repetition-sources';
import { structuredData } from './structured-data';
import {
  STRUCTURED_DECLARATIONS,
  STRUCTURED_ITEM,
} from './structured-payload-test-kit';
import { block } from './test-graph';

const graph = {
  nodes: [
    block({
      id: 'receber',
      type: 'receive-task',
      data: { label: 'Receber', messageRef: 'm-pedido', outputKey: 'pedido' },
    }),
  ],
  edges: [],
};
const steps = offeredSteps({ graph, declarations: STRUCTURED_DECLARATIONS });

describe('dados de uma carga estruturada', () => {
  it('oferece cada valor do objeto pelo caminho inteiro e a lista inteira', () => {
    const offered = structuredData(STRUCTURED_ITEM).map(
      ({ key, label, type }) => [key, label, type],
    );

    expect(offered).toEqual([
      ['motivo', 'Motivo', 'text'],
      ['cliente.nome', 'Cliente: Nome', 'text'],
      ['cliente.idade', 'Cliente: Idade', 'number'],
      ['cliente.vip', 'Cliente: Cliente antigo', 'checkbox'],
      ['cliente.endereco.cidade', 'Cliente: Endereço: Cidade', 'text'],
      ['canais', 'Canais', 'list'],
      ['itens', 'Itens', 'list'],
    ]);
  });

  it('leva as opções da escolha de dentro do objeto', () => {
    const state = structuredData(PURCHASE_ITEM).find(
      ({ key }) => key === 'endereco.uf',
    );

    expect(state).toMatchObject({ type: 'choice', options: ['SP', 'RJ'] });
  });

  it('não oferece nada da carga sem estrutura', () => {
    expect(structuredData(undefined)).toEqual([]);
    expect(structuredData({ id: 'vazio' })).toEqual([]);
  });

  it('chega ao catálogo pela chave da tarefa que recebe a mensagem', () => {
    const [received] = steps;

    expect(received.key).toBe('pedido');
    expect(received.data).toEqual(structuredData(STRUCTURED_ITEM));
  });
});

describe('listas de uma carga estruturada', () => {
  it('não servem ao "para cada", que só percorre um campo de lista desenhado', () => {
    expect(listSources({ graph, steps })).toEqual([]);
  });

  it('servem à etapa que se repete, a de valores e a de objetos', () => {
    const paths = repetitionSources(steps).map(({ path }) => path);

    expect(paths).toEqual(['etapas.pedido.canais', 'etapas.pedido.itens']);
  });

  it('ficam de fora da repetição quando um item não abre uma instância', () => {
    const data = structuredData({
      ...PURCHASE_ITEM,
      structure: {
        type: 'object',
        properties: {
          ...PURCHASE_ITEM.structure?.properties,
          respostas: { type: 'array', items: { type: 'boolean' } },
        },
      },
    });
    const step = { nodeId: 'receber', key: 'pedido', name: 'Receber', data };
    const paths = repetitionSources([step]).map(({ path }) => path);

    expect(paths).toEqual(['etapas.pedido.canais', 'etapas.pedido.datas']);
  });
});
