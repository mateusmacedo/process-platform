# Retorno da fatia 14.2 no painel (issue #169)

Situação: código e testes escritos até o fim, no painel e no e2e. **Nada foi rodado** (nem tipos, nem testes, nem Biome), por proibição do pedido. A rota da conversão já entrou em `panel-api-routes.ts`, com a autorização do team-lead.

## Arquivos

Painel (`apps/frontend/backoffice/src`):

- `app/(painel)/processos/model/`
  - alterados: `declarations.ts`, `declarations.spec.ts`, `draft-declarations.ts`, `draft-declarations.spec.ts`
  - novos: `item-structure-reading.ts`, `structure-fields.ts`, `structure-field-edits.ts`, `structure-issues.ts`, o `.spec.ts` de cada um e `item-structure-test-kit.ts`
- `app/(painel)/processos/definitions/`
  - alterados: `item-card.tsx`, `item-structure-fields.tsx`, `items-tab.tsx`, `property-fields.tsx`, `declaration-card.tsx` (só o aviso), `definitions-dialog.spec.tsx` (um teste a mais)
  - novos do editor: `field-type-select.tsx`, `property-type-fields.tsx`, `structure-texts.ts`
  - novos da importação: `structure-import.tsx`, `import-preview.tsx`, `structure-outline.tsx`, `use-schema-conversion.ts`, `schema-file.ts`, `imported-structure.ts`
  - novo do aviso: `nested-payload-notice.tsx`
  - testes novos: `item-structure-fields.spec.tsx`, `structure-import.spec.tsx`, `structure-texts.spec.ts`, `schema-file.spec.ts`, `imported-structure.spec.ts`, `nested-payload-notice.spec.tsx`, com o apoio `items-tab-test-kit.tsx`
- `shared/api/`
  - alterados: `process-api.ts`, `process-api-fake.ts`
  - novos: `schema-conversion-contract.ts`, `schema-conversion-readers.ts`, `process-api-conversion.spec.ts`

E2E (`apps/frontend/backoffice-e2e/src`):

- novos: `process-item-structures.spec.ts`, `support/process-service/schema-conversion-handlers.ts`, `support/process-service/schema-conversion-sample.ts`
- alterados: `support/process-service/fake-process-service.ts` (duas linhas) e `support/panel-api-routes.ts` (só `|schema-conversions$` em `PROCESS_AREA`, autorizado)

Conferidos e sem mudança: `model/event-types.ts`, `model/event-data.ts`, `model/data-catalog.ts` e `model/declaration-edits.ts`. Os três primeiros chegam à estrutura por `propertiesOf` ou só perguntam se ela existe, e por isso seguem só com os campos simples.

## Decisões

Cada uma com as opções, a escolhida e o porquê, registradas no momento da escolha.

### D1. Onde ficam os tipos do objeto e da lista

- Opções: (a) arquivo novo de tipos; (b) um bloco em `declarations.ts`, ao lado de `ItemStructure`.
- Escolhida: (b).
- Por quê: `ItemStructure` precisa dos tipos novos e eles precisam de `SchemaProperty`, que mora ali. Em arquivo novo haveria ciclo de import, e o Biome trata ciclo como erro (`noImportCycles`, `biome.json`).

### D2. `propertiesOf` continua só com os campos simples

- Opções: (a) alargar `ItemProperty` com grupo e lista; (b) manter `propertiesOf` como está e criar uma leitura à parte para o editor.
- Escolhida: (b), com `structureFieldsOf` em `model/structure-fields.ts`.
- Por quê: `propertiesOf` alimenta o catálogo de dados, a carga do evento e a simulação, aqui e na frente das mensagens (GH-182), e todos só levam campo simples. É a mesma separação do serviço.

### D3. A leitura do documento em arquivo próprio, sem importar `draft-declarations.ts`

- Opções: (a) importar os auxiliares de `draft-declarations.ts`; (b) mover os auxiliares para um arquivo comum; (c) arquivo autossuficiente.
- Escolhida: (c), `model/item-structure-reading.ts`.
- Por quê: (a) cria ciclo; (b) repete a divisão que a outra frente já fez (`934fe8ce`, na `feat/GH-185-service-interfaces-and-contracts`: `draft-members.ts` e `draft-items.ts`) e daria conflito. Com (c), no merge só a chamada muda de lugar, para o `readItem` de `draft-items.ts`.

O team-lead pediu depois que a leitura ficasse em `model/draft-structures.ts`. **Mantive o nome `item-structure-reading.ts`**, porque `draft-structures.ts` já existe, aqui e nas duas branches da outra sessão, com outro assunto: ramos, mapeamentos, campos da etapa, responsável e subprocesso, usados por `draft-fields.ts`.

- Opções: (a) escrever por cima, o que quebraria `draft-fields.ts`; (b) somar as 301 linhas às 158 que estão lá, num arquivo que a outra branch também tem; (c) manter o arquivo próprio.
- Escolhida: (c).
- Por quê: atende ao que o pedido quer. A leitura inteira está num arquivo só meu, só importa `declarations.ts` e `stored-values.ts`, e em `draft-declarations.ts` ficou só a chamada. Nenhum arquivo meu usa os três nomes reservados. Os limites (30, 5, 200) ficam em `structure-fields.ts`, porque a leitura não corta o que passa deles: a tela mostra o documento inteiro e o serviço aponta o problema.

### D4. `withProperties` sai

- Opções: (a) manter ao lado do gravador novo; (b) remover, com os casos do spec passando para o gravador novo.
- Escolhida: (b); quem grava é `withStructureFields`.
- Por quê: só o cartão do item o usava, e agora ele apagaria os campos de dentro de quem o chamasse por engano.

### D5. Confirmação e prévia no lugar, sem janela dentro da janela

- Opções: (a) `ConfirmModal` por cima de "Definições do processo"; (b) confirmação e prévia dentro da própria janela.
- Escolhida: (b).
- Por quê: o `CModal` do CoreUI 5.13.1 escuta o `keydown` no `document`, então um Esc fecharia as duas janelas, e ao fechar ele tira o `modal-open` e o `overflow` do `body` com a de fora ainda aberta (`CModal.tsx`, l.138 a 216). O painel não tem nenhum caso de janela dentro de janela.

### D6. Os campos de dentro ficam sempre abertos

- Opções: (a) abrir e fechar cada grupo; (b) mostrar os campos do grupo no lugar, sempre abertos.
- Escolhida: (b).
- Por quê: o pedido diz "o grupo abre os campos no lugar", e um grupo fechado esconderia o problema apontado num campo de dentro. O caminho completo vai no nome de cada campo (`Campo itens[].preco`), na legenda do grupo e nos botões.

### D7. Quando a troca de tipo pergunta

- Opções: (a) perguntar em toda troca; (b) só quando há campos de dentro, no grupo e na lista de grupos; (c) aproveitar os campos na troca de grupo para lista de grupos.
- Escolhida: (b), sempre avisando a perda, inclusive de grupo para lista.
- Por quê: é o que o pedido diz ("trocar o tipo de um grupo com campos pede confirmação, porque os campos de dentro se perdem"). Remover um campo segue sem pergunta, como hoje: o desfazer traz de volta.

### D8. Onde aparece cada problema

- Opções: (a) todos no cartão do item, como hoje; (b) cada um no campo do caminho e, no cartão, os que não casam com nenhum campo.
- Escolhida: (b), com `placeIssues` em `model/structure-issues.ts`.
- Por quê: o serviço manda o caminho (`pedido.itens[].preco`). O de `pedido.canais[]` aparece no campo da lista. Cada problema aparece uma vez só, e nenhum some.

### D9. Os limites na tela

- Opções: (a) deixar o serviço apontar; (b) impedir na tela o que passaria do limite.
- Escolhida: (b): 30 campos por grupo e 200 no total desligam o "Adicionar campo" com o motivo ao lado; no quinto nível o "Grupo de campos" sai da lista de tipos, com a nota; 50 opções de 80 caracteres são cobradas ao gravar as opções. O documento que já chega fora do limite aparece inteiro, e o serviço aponta o problema.
- Por quê: o pedido põe os limites do contrato na própria tela. Os números são os de `StructureLimits.java`.

### D10. Membro desconhecido conta como ajuste na leitura

- Opções: (a) tirar em silêncio, como a leitura de antes; (b) contar no aviso de ajustes que o editor já mostra ao abrir.
- Escolhida: (b).
- Por quê: "leitura estrita" e "sem perder nada". O serviço não grava membro fora do recorte, então o documento que vem dele não muda de contagem.

### D11. A pergunta some quando não há mais o que perder

- Opções: (a) manter a pergunta aberta até a pessoa responder; (b) fechá-la se os campos de dentro saírem antes da resposta.
- Escolhida: (b).
- Por quê: aberta, ela diria que apaga zero campos.

### D12. O que a prévia da importação traz além do pedido

- Opções para a descrição do arquivo, que o serviço devolve: (a) ignorar; (b) gravar sempre na documentação do item; (c) uma caixa na prévia, marcada quando o item ainda não tem documentação.
- Escolhida: (c).
- Por quê: ignorar perderia texto sem aviso, e gravar sempre apagaria a documentação que a pessoa escreveu. **É um acréscimo ao pedido**: para tirar, saem o `CheckField` e o estado `describes` de `import-preview.tsx`.

### D13. A coleção vem do arquivo

- Opções: (a) aplicar só a estrutura; (b) aplicar também se é coleção.
- Escolhida: (b).
- Por quê: a prévia diz se é coleção, e o que ela mostra é o que entra. Consequência: importar uma lista num item que já é a carga de um erro faz o item aparecer como "(inválido)" no cartão do erro, como já acontece ao marcar "É uma coleção" à mão.

### D14. Arquivo de que nenhum campo coube

- Opções: (a) deixar usar a estrutura vazia; (b) mostrar o que não coube, sem o botão de usar.
- Escolhida: (b).
- Por quê: usar apagaria a estrutura do item e não poria nada no lugar.

### D15. Resposta que a tela não lê por inteiro

- Opções: (a) mostrar o que deu para ler; (b) recusar.
- Escolhida: (b), com "O servidor deu uma resposta inesperada.".
- Por quê: a prévia promete o que vai entrar. O que a leitura tirasse não estaria nem na estrutura nem na lista do que não coube.

### D16. Mensagem da recusa

- Opções: (a) o texto fixo da tela para `invalid_input`; (b) o texto do serviço no 400.
- Escolhida: (b); no 403 e nos demais vale o texto da tela, e o 413 do BFF tem texto próprio.
- Por quê: só o serviço sabe o que há de errado no arquivo, e o pedido manda mostrar a mensagem dele.

### D17. Tamanho do arquivo

- Opções: (a) comparar `file.size`; (b) comparar o número de caracteres do texto.
- Escolhida: (b), e o arquivo com mais bytes do que 512.000 caracteres podem ocupar (três por caractere) é recusado sem ser lido.
- Por quê: o limite do serviço é em caracteres, e um texto com acentos tem mais bytes do que caracteres.

### D18. O aviso da carga fica sempre no cartão, vazio quando não há o que dizer

- Opções: (a) criar o elemento só quando há aviso; (b) um `<output>` permanente.
- Escolhida: (b), em `nested-payload-notice.tsx`.
- Por quê: o leitor de tela anuncia a mudança do que já estava na página.

### D19. A conversão no e2e responde um exemplo fixo

- Opções: (a) reescrever o conversor em TypeScript; (b) resposta fixa para qualquer arquivo que seja JSON, e a recusa para o que não é.
- Escolhida: (b).
- Por quê: a regra é do serviço, que tem os testes dela. O pedido e a resposta são conferidos contra o `openapi.yaml`, que já tem a rota.

## Textos novos da tela

- Tipos: "Grupo de campos", "Lista". Seleção: "Cada item da lista".
- Estrutura: "Campos de <caminho>", "Campos de cada item de <caminho>", "Nenhum campo neste grupo.", "Adicionar campo em <caminho>" (nome acessível).
- Limites: "Aqui não cabe um grupo de campos: a estrutura vai até 5 níveis.", "A estrutura vai até 5 níveis.", "Aqui cabem até 30 campos.", "A estrutura inteira tem até 200 campos, contados os de dentro dos grupos.", "Use até 50 opções.", "Cada opção tem até 80 caracteres."
- Troca de tipo: "Trocar o tipo de "<caminho>" apaga os N campos de dentro." (ou "o campo de dentro"), "Manter como está", "Trocar e apagar".
- Importação: "Importar JSON Schema" (nome acessível com "em <item>" ou "como item novo"), "Arquivo JSON Schema", "Lendo o arquivo…", "Prévia pronta. Nada muda no item até você usar a estrutura.", "Estrutura que vai entrar", "É uma coleção: a raiz do arquivo é uma lista, e o item guarda vários valores.", "Não é uma coleção: o item guarda um valor só.", "O que não coube", "raiz do arquivo", "Tudo o que o arquivo traz coube.", "Nenhum campo do arquivo coube na estrutura.", "Usar a descrição do arquivo como documentação: "<texto>"", "Este item já tem uma estrutura: ela será trocada inteira pela do arquivo.", "Usar esta estrutura", "Cancelar" (nome acessível "Cancelar a importação").
- Recusas da importação: "O arquivo tem mais de 512.000 caracteres. Escolha um arquivo menor.", "O arquivo <nome> está vazio.", "Não foi possível ler o arquivo <nome>.", "O arquivo é grande demais para enviar. Escolha um arquivo menor."
- Aviso da carga: "A carga só leva campos simples: os campos "endereco" e "itens" não vão com o erro. Com grupo ou lista na estrutura, a versão não é publicada."

## O que não foi testado

- Nada foi executado. Só li o código e conferi, com um script de leitura, que todo import existe, é exportado e é usado, e as larguras de linha. `pnpm format` pode reagrupar algumas quebras.
- A tela não foi aberta no navegador.
- Nenhum teste cobre o limite de 200 campos com 200 campos na tela, porque o jsdom ficaria lento; ele é testado na função que decide (`structure-texts.spec.ts`).
- O conversor de verdade não foi exercitado pela tela: os testes de unidade usam o falso da API e o e2e usa a resposta fixa. Fica para a conferência no Floci.

## O que quebra ou falta fora da lista

1. **`apps/frontend/backoffice-e2e/src/panel-api-routes.spec.ts`, `PROCESS_CALLS` (recomendado).** A tabela confere quem é o dono de cada chamada, e a rota nova não está nela. Nada quebra sem a linha. A autorização foi só para a constante, então não toquei. Trecho, depois de `['GET', '/activity-types'],`:

```ts
  ['POST', '/schema-conversions'],
```

2. **`processos/properties/event-payload-fields.tsx`, `ThrownPayload` (recomendado).** No bloco que lança o evento, os campos aninhados somem da lista de expressões sem explicação. O componente já existe; falta pôr, como primeiro filho do fragmento devolvido:

```tsx
<NestedPayloadNotice
  carrier={`${EVENT_TYPE_SPECS[definition.type].article} ${EVENT_TYPE_SPECS[definition.type].noun}`}
  item={structure}
/>;
```

com `import { NestedPayloadNotice } from '../definitions/nested-payload-notice';`. Não cria ciclo: o aviso só importa o modelo.

3. **`processos/simulation-event-form.tsx`, `EventAnswerForm` (recomendado).** O mesmo caso no formulário da simulação: `payloadProperties` devolve só os campos simples. Para avisar, a função precisa devolver também o item, e o aviso entra antes de `properties.map`.

## Encontro com a outra sessão

- **Mensagens (`feat/GH-182-bpmn-messages`), `declaration-card.tsx`**: o `StructureSelect` de lá usa `structureRefOf(declaration, type)`, e o cartão também serve a mensagens. No merge, o `item` do `NestedPayloadNotice` passa a sair de `structureRefOf(declaration, type)`. Se a mensagem puder levar grupo e lista, o aviso não aparece nela: `type === 'message' ? null : <NestedPayloadNotice ... />`. O serviço desta fatia só cita erro, escalação e sinal em `nested-payload-structure`.
- **`items-tab.tsx`**: está igual nas duas frentes, sem conflito.
- **`draft-declarations.ts` com a `feat/GH-185-service-interfaces-and-contracts`**: a leitura do item de lá está em `model/draft-items.ts`. Na junção:
  1. em `draft-items.ts`, `structure: readStructure(value.structure, tally)` vira `structure: readItemStructure(value.structure, tally)`, com `import { readItemStructure } from './item-structure-reading';`;
  2. saem de `draft-items.ts` as funções `isSchemaType`, `isOptionList`, `isDate`, `readProperty`, `readProperties` e `readStructure`, e os imports que só elas usavam: `ItemStructure`, `SchemaProperty`, `TYPE_LANGUAGE`, `isText` e `readList`;
  3. em `draft-declarations.ts` vale a versão de lá, sem o import de `readItemStructure`.

## Dúvidas, com a minha recomendação

1. A caixa da descrição (D12) fica? Recomendo que sim.
2. O item 2 da lista acima entra nesta fatia? Recomendo que sim: é uma linha, e sem ela o campo some no bloco sem explicação, o que o pedido proíbe.

## Limitações que já existiam

- Um campo cujo nome só tem dígitos (`1`, `20`) vai para o começo da lista, porque o JavaScript ordena assim as chaves de um objeto.
- Ao editar um campo, a ordem de `required` passa a seguir a dos campos. O significado não muda.

## Linhas para `docs/guides/backoffice-api.md`

Na tabela, depois de "Catálogo de atividades" (l.39):

```md
| Conversão de JSON Schema | Serviço `process`: `POST .../schema-conversions` recebe o texto do arquivo (`schema`, até 512.000 caracteres) e devolve a estrutura que cabe num item de dados, se ela é coleção, a descrição e o que não coube (`omissions`, com o caminho e o motivo). Não grava nada: quem grava é o rascunho. O cliente é o `convertSchema` do `ProcessApi` (chave `processes`), usado em "Importar JSON Schema", na aba "Itens de dados" das definições do processo |
```

Na lista do e2e (l.106), a lista de rotas do `process` simulado ganha `/schema-conversions`: "(`/processes...`, `/node-types`, `/activity-types`, `/schema-conversions`, `/connections...` e `/partners...`)". Depois do trecho da comparação, cabe: "A conversão de JSON Schema responde um exemplo fixo para qualquer arquivo que seja JSON (`schema-conversion-sample.ts`)."
