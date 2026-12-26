import { structureFieldsOf } from '../model/structure-fields';
import { STRUCTURED_ITEM } from '../model/structured-payload-test-kit';
import { payloadHint } from './payload-hint';

const hintOf = (name: string) => {
  const field = structureFieldsOf(STRUCTURED_ITEM).find(
    (candidate) => candidate.name === name,
  );
  if (field === undefined) {
    throw new Error(`campo ${name} fora da estrutura`);
  }
  return payloadHint(field);
};

describe('ajuda da expressão de um campo da carga', () => {
  it('mostra o objeto montado com os nomes da estrutura', () => {
    expect(hintOf('cliente')).toBe(
      "A expressão devolve o objeto inteiro, como {'nome': etapas.pedido.nome, 'idade': etapas.pedido.idade}.",
    );
  });

  it('monta o objeto de dentro do outro', () => {
    const hint = payloadHint({
      type: 'group',
      name: 'pedido',
      title: '',
      required: false,
      closed: false,
      fields: structureFieldsOf(STRUCTURED_ITEM).filter(
        ({ name }) => name === 'cliente',
      ),
    });

    expect(hint).toContain("{'cliente': {'nome': etapas.pedido.nome, ");
  });

  it('mostra a lista de objetos com um item montado', () => {
    expect(hintOf('itens')).toBe(
      "A expressão devolve a lista inteira, com um objeto por item, como [{'produto': etapas.pedido.produto, 'quantidade': etapas.pedido.quantidade}].",
    );
  });

  it('mostra a lista de valores pela leitura de outra', () => {
    expect(hintOf('canais')).toBe(
      'A expressão devolve a lista inteira, como etapas.pedido.canais.',
    );
  });

  it('não diz nada no campo simples', () => {
    expect(hintOf('motivo')).toBeUndefined();
  });
});
