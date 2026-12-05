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

Alternativas que ficaram de fora: um formato próprio de campos (mais simples agora, mas vira um segundo formato, com conversor, quando formulários de tarefa usarem JSON Schema); JSON Schema livre por tipo (pede já um editor de esquema e um gerador de formulários genérico, e esquemas livres criados por quem usa não cabem depois num recorte).

## Consequências

- **Ganhos**: um só formato de descrição para campos de cartão e mensagens e, adiante, para formulários; a regra de validação mora no backend.
- **Custos e riscos**: o `board` mantém duas conferências, a do recorte no tipo e a dos valores no cartão. Se o painel passar a validar antes de enviar, com o Ajv, é preciso provar antes que o Ajv e o `networknt` dão o mesmo resultado para o recorte.
- **Gatilho de revisão**: necessidade de um tipo de campo fora do recorte (lista de valores, pessoa, arquivo, objeto aninhado) ou a adoção de um gerador de formulários por esquema que peça outro formato.
