# Pedido: a tela da carga com objeto e lista (8.7) e do erro do serviço tratado no desenho (8.8)

Escreva de ponta a ponta, com os testes de componente e o e2e, a parte da tela das fatias 8.7 e 8.8 da issue #163. O serviço está pronto e com commit na worktree (`git log --oneline -3`; `git show 863c23136 --stat` lista o que mudou). Você escreve só em `apps/frontend/**`; todo o resto da worktree é meu e muda enquanto você trabalha.

## Leia primeiro

- `apps/frontend/backoffice/AGENTS.md`, `apps/frontend/backoffice-e2e/AGENTS.md` e a rule `apps/frontend/backoffice-e2e/.agents/rules/simulated-run.md`.
- `plans/backend/13-partes/08-tarefas.md`: a tabela "Escopo revisto em 25/12/2026" (manda sobre o resto) e as seções 8.7 e 8.8.
- No relatório `plans/backend/13-relatorio-de-decisoes.md`, as entradas "Friday (26/12 01:00)" e "Friday (26/12 01:35)".
- O serviço, para as formas exatas: em `packages/process-graph/src/main/java/dev/processplatform/process/graph/domain/model/`, `PayloadValues`, `StructurePath`, `StructuredFields`, `RunTaskData` e `RunPayloads`; `CorrelationRules` no núcleo do `process`; `apps/backend/run/.../rest/FieldValues.java` e os OpenAPI do `run` e do `process`.

## O que mudou no serviço

- A carga de mensagem, erro, escalação e sinal leva a estrutura inteira: objeto, lista de valores e lista de objetos, até 5 níveis. A validação `nested-payload-structure` não existe mais.
- Cada campo da raiz da estrutura tem uma expressão CEL só, que devolve o valor inteiro (o objeto vem como `{'nome': etapas.pedido.nome}` ou da leitura de outro objeto). Campo de dentro que não serve sai sozinho do objeto; item que não serve tira a lista inteira; o aviso traz o caminho (`cliente.idade`, `itens[2]`).
- As expressões leem por dentro do objeto: `etapas.origem.cliente.nome`. A lista não se lê por posição (`itens[0]` não existe no dialeto): usa `map`, `filter`, `exists`, `all` e `size()`.
- A correlação aceita o caminho por dentro da mensagem: `mensagem.cliente.codigo`.
- Os dados mostrados na tarefa já chegam achatados ("Cliente: Nome" como campo próprio; a lista de objetos como grupo com linhas): nada muda ali.
- O dado guardado na execução é o objeto e a lista como JSON.

## O que entregar

1. **Tirar o aviso**: `definitions/nested-payload-notice.tsx` e o spec dele (com `trash`), `nestedFieldNames`, os usos em `declaration-card.tsx`, `properties/event-payload-fields.tsx` e `simulation-event-form.tsx`, e os testes que afirmam que objeto e lista não vão (`definitions-dialog.spec.tsx`, `event-definitions.spec.tsx`, `simulation-event-answers.spec.tsx`, `structure-fields.spec.ts`). Um teste que afirmava o comportamento velho passa a afirmar o novo; não apague cobertura.
2. **Enviar e lançar**: uma expressão por campo da raiz, também para o grupo e a lista, em `event-payload-fields.tsx` e `message-fields.tsx`. O campo de grupo e o de lista dizem o que a expressão devolve, com um exemplo montado com os nomes da própria estrutura.
3. **Dados disponíveis** (`model/data-catalog.ts` está no teto de linhas: regra nova em arquivo próprio): o objeto oferece cada folha pelo caminho inteiro, com o rótulo "Cliente: Nome"; a lista é oferecida como lista. Confira quem monta a referência a partir de `key` (campo escolhido, `pinned-keys`, fontes do "Para cada" e da etapa que se repete, condição montada por campos) e faça o caminho com ponto funcionar em cada um, ou deixe de oferecê-lo onde o serviço não o aceita, com a prova lida no serviço.
4. **Correlação** (`model/correlation.ts`, `correlation-view.ts`): oferecer e reconhecer o caminho por dentro da mensagem, na mesma regra do `CorrelationRules`.
5. **Digitar uma carga** (`event-payload.tsx`, usado pela simulação e por `viewer/message-dialog.tsx`): entrada no tipo de cada campo, recursiva: o grupo é um `fieldset` com os campos de dentro; a lista acrescenta e remove itens, de valor simples ou de grupo. Sem editor de JSON. `payloadValues` monta o objeto e a lista; o que fica em branco sai (o objeto sem nada dentro não vai); `isPayloadComplete` cobra o obrigatório de dentro de um grupo só quando o grupo é obrigatório ou foi preenchido. Reaproveite `simulation-field-input.tsx` e os componentes de linhas do formulário que já existirem. Respeite o teto de 100 itens e os 5 níveis.
6. **Mostrar**: onde a execução, a simulação e a linha do tempo mostram o valor de uma carga ou de um dado, o objeto e a lista de objetos aparecem legíveis ("Nome: Ana; Cidade: Recife"), e nunca `[object Object]`. Procure cada lugar que transforma valor em texto (`process-data.ts`, `step-instance-text.ts`, `viewer/step-details.ts`, `run-data`) e use uma função só. O aviso de campo fora da estrutura mostra o caminho.
7. **8.8**: a tela da operação importada na tarefa de serviço já existe (`properties/block-operation-field.tsx`, `operation-select.tsx`). Confira que a borda de erro da tarefa com operação oferece os erros da operação como o serviço os valida (`OperationRules`, `OperationContractRules`) e escreva o que faltar.
8. **E2E**: `process-message-tasks.spec.ts`, com o caminho de ponta a ponta: a tarefa de recebimento guarda uma mensagem com objeto e lista de objetos, a tarefa seguinte mostra os dados e o envio leva o objeto montado; e a tarefa de serviço com operação que falha e segue pela borda de erro até a tarefa de tratamento. Se a segunda parte couber melhor em `process-interfaces.spec.ts` ou `process-boundary-errors.spec.ts`, ponha lá. O motor simulado e o contrato conferido contra o OpenAPI continuam valendo; nada de caso repetido do que o teste de componente já prova.
9. **Textos**: README do painel e `AGENTS.md`/rule do e2e, só nas linhas que ficaram falsas ou incompletas.

Use `supportedText` de `shared/api/api-result.ts` em texto por código de erro. Um teste não pode disparar evento `error` na janela sem ouvinte: o Vitest reprova a rodada. O painel não usa jest-dom e não avalia CEL.

## Requisitos que a tela ajuda a fechar

8.7: 01:01-156 a 158, 07:07-094, 104, 105, 111, 235, 08:08-194, 195, 09:09-095 a 100. 8.8: 01:01-077 a 079, 344, 345, 347, 07:07-081, 083, 08:08-193, 09:09-093, 094.

## LIMITES (valem do início ao fim)

- Trabalhe só na worktree GH-165 (`.claude/worktrees/GH-165` do repositório; o diretório corrente da ferramenta muda sozinho), com caminhos absolutos em todo comando. Outros agentes podem escrever nela: não toque nem reverta o que não é seu.
- NÃO rode validação: nada de gradle, nx, pnpm, tsc, vitest, biome, go, playwright nem docker. Quem valida é a sessão.
- NÃO faça commit, push, checkout, stash, merge nem mude de branch. NÃO abra subagentes. Nada de rede. NÃO use o Serena. Nunca `rm`: use `trash`.
- A junção com a outra frente já foi feita: edite os arquivos no lugar natural deles, respeitando os tetos de tamanho.
- Código em inglês; texto para a pessoa, Javadoc e log no idioma dos vizinhos. Comentário só do porquê, acima da declaração, nunca dentro do corpo. Limites de tamanho das rules.
- Sonar sem achado: padrão de record em Java, `Set` para conferir existência, sem literal repetido, sem teste sem asserção, `includes` no lugar de `some`, `dataset` no lugar de `getAttribute('data-...')`, sem ternário aninhado.
- Nada suposto: a dúvida vai no retorno, com a sua recomendação. Biblioteca nova não entra.
- Espere qualquer comando dentro do seu turno, com tempo limite; só encerre com o retorno gravado.

## Retorno

Grave em `tmp/friday-13/pacote-165/retorno-8-7-tela.md`, na worktree GH-234 (fora do git), atualizado a cada frente concluída: situação de cada item; cada decisão com **Opções**, **Escolhida** e **Por quê**; dúvidas com a recomendação; arquivos novos, alterados e removidos por projeto; o que não foi testado e onde olhar primeiro numa falha; e a tabela dos requisitos com o teste que prova cada um. A mensagem final tem até 30 linhas, com o caminho do retorno.
