# ADR 0035: Campos por tipo de cartão como recorte de JSON Schema

- **Status**: Aceito
- **Data**: 2026-12-04

## Contexto

O tipo de cartão do painel tem só nome e cor (`BoardCardType` em `apps/frontend/backoffice/src/app/(painel)/quadro/model/board.ts`): um "Pedido" e um "Patrimônio" pedem os mesmos dados. O serviço `board` passa a ser dono dos tipos de cartão ([ADR 0030](./0030-fronteira-dos-servicos-de-quadros-e-processos.md)), e cada tipo precisa declarar os campos que os cartões dele preenchem, com a validação no backend.

Duas decisões do repositório já apontam o formato. Os dados entre etapas de um processo têm os tipos número decimal, verdadeiro ou falso e texto, com a data como texto `AAAA-MM-DD` ([ADR 0019](./0019-dados-entre-etapas-e-expressoes-em-cel.md)). As mensagens entre serviços são descritas em JSON Schema 2020-12, validadas no Java pelo `com.networknt:json-schema-validator` e no TypeScript pelo Ajv ([ADR 0031](./0031-contratos-entre-linguagens.md)). Formulários de tarefa humana e entradas de atividade vão precisar do mesmo tipo de descrição.

## Decisão

- Cada tipo de cartão declara os campos como um **recorte de JSON Schema 2020-12**: um objeto com `properties` e `required`, em que cada campo é de um destes tipos:
  - texto: `type: string`;
  - número decimal: `type: number`;
  - data: `type: string` com `format: date` (`AAAA-MM-DD`);
  - sim ou não: `type: boolean`;
  - lista de opções: `type: string` com `enum`.
- Cada campo tem `title`, o rótulo na tela, e pode ter `default`, o valor inicial. Campo obrigatório é o que está em `required`.
- O `board` recusa, ao gravar o tipo, o esquema que sai do recorte. Em todo comando que altera os valores de um cartão, confere os valores contra o esquema do tipo e responde `422 invalid_card_fields` com os campos recusados. A validação usa o validador do ADR 0031, atrás de uma porta do núcleo.
- O valor de cada campo é guardado com o cartão, pelo nome do campo. Campo sem valor fica ausente, nunca nulo, como no ADR 0019.
- O painel desenha os campos do recorte com os componentes do CoreUI e não decide se o valor é válido: quem decide é o `board`. Um gerador de formulários por esquema no painel é decisão à parte, apresentada com evidência antes de adotar.
- **No `board`** (rotas e fatos no [ADR 0037](./0037-modelo-de-dominio-do-board.md)):
  - o esquema é definido por `PUT {ws}/boards/{boardId}/card-types/{typeId}/fields`; a resposta traz o recorte com `$schema` (só o 2020-12), `type: object` e `additionalProperties: false`, que a rota aceita de volta;
  - limites: nome de campo com letra, números e `_`, até 40 caracteres; até 30 campos por tipo; rótulo até 80 caracteres; lista de 1 a 50 opções de até 80 caracteres; texto até 1.000 caracteres e nunca vazio (o valor sai com `null`);
  - o `default` é só o valor inicial da tela: o `board` confere que ele serve ao campo e não o grava no cartão sozinho;
  - o esquema fora do recorte responde `400 invalid_input`, com cada ponto recusado em `fields` (`properties.valor.type`); os valores recusados respondem `422 invalid_card_fields`, com cada campo e o motivo em `fields`, em mensagens do `board` pelo rótulo do campo, e não as da biblioteca; o `format: date` vale como asserção, que o 2020-12 deixa desligada por padrão;
  - o cartão entra num tipo com os valores dele (`PUT {ws}/cards/{cardId}/type`), e os valores mudam também no `PATCH` do cartão; trocar de tipo troca os valores, e os de campos que o tipo não tem mais saem quando os campos do cartão são gravados de novo; o tipo que algum cartão usa não sai do catálogo (`409 card_type_in_use`).
- **Na estrutura de um item de dados do processo** ([ADR 0057](./0057-eventos-mensagens-sinais-erros-e-escalacoes.md)), o recorte tem mais dois tipos de campo, que o tipo de cartão não aceita:
  - objeto: `type: object`, com `properties` e `required`;
  - lista: `type: array`, com `items` de um tipo simples ou de um objeto. Lista dentro de lista não entra;
  - limites: 5 níveis de campos, 30 campos por objeto e 200 na estrutura inteira; nome, rótulo e lista de opções têm os mesmos limites em qualquer nível;
  - a carga de um evento (mensagem, erro, escalação e sinal) leva a estrutura inteira, com objeto e lista. O campo de dentro que não serve sai sozinho do objeto; o item que não serve tira a lista inteira; e o aviso diz o caminho (`cliente.idade`, `itens[2]`).
- **A estrutura pode nascer de um arquivo JSON Schema** (2020-12, 2019-09 ou draft 7), convertido por `POST {ws}/schema-conversions` do `process`, que não grava nada. O que cabe no recorte entra, e o que não cabe volta numa lista com o caminho e o motivo. O `$ref` só é seguido dentro do próprio arquivo: nenhum endereço de fora é buscado.

Alternativas que ficaram de fora: um formato próprio de campos (mais simples agora, mas vira um segundo formato, com conversor, quando formulários de tarefa usarem JSON Schema); JSON Schema livre por tipo (pede já um editor de esquema e um gerador de formulários genérico, e esquemas livres criados por quem usa não cabem depois num recorte).

## Consequências

- **Ganhos**: um só formato de descrição para campos de cartão e mensagens e, adiante, para formulários; a regra de validação mora no backend.
- **Custos e riscos**: o `board` mantém duas conferências, a do recorte no tipo e a dos valores no cartão. Se o painel passar a validar antes de enviar, com o Ajv, é preciso provar antes que o Ajv e o `networknt` dão o mesmo resultado para o recorte.
- **Gatilho de revisão**: necessidade de um tipo de campo do cartão fora do recorte (lista de valores, pessoa, arquivo, objeto aninhado; o grupo de linhas e o arquivo do formulário da etapa, dos ADRs [0041](./0041-listas-laco-declarado-e-para-cada.md) e [0053](./0053-arquivos-do-formulario-no-s3.md), não passam por aqui, porque o formulário não usa o recorte), de objeto ou lista na carga de um evento, ou a adoção de um gerador de formulários por esquema que peça outro formato.
