# Pedido ao agente `desenho-186`

Descrição: desenho da importação de contratos (issue #186), com o vínculo da operação com o transporte e a execução dela.

Projeto process-platform. Você SÓ LÊ o repositório e escreve UM arquivo, o desenho. Trabalha na worktree isolada em que abriu, a partir da branch `feat/GH-185-service-interfaces-and-contracts`.

## O que foi decidido pelo mantenedor (25/12/2026)

- Critério: o que tem uso prático num processo interno de empresa. A importação deixa de ser só de WSDL: entra um arquivo, e saem `Interface`, `Operation`, mensagens e itens de dados com a estrutura, que a tarefa automatizada usa. O resto do sistema não sabe de que formato veio.
- Formatos, em ordem: OpenAPI 3 e Swagger 2; webhook a partir de um exemplo de JSON; WSDL 1.1, com o envio SOAP e o `EndPoint` ligado à conexão; coleção do Postman. JSON Schema já é lido pela parte 14 (#169).
- O vínculo da operação com o transporte (método, caminho, parâmetros e autenticação) mora em lugar próprio, neutro de formato, fora da `Operation` do BPMN.
- Ficam de fora: WSDL 2.0, XML Schema como estrutura do processo, AsyncAPI, GraphQL e gRPC.
- Biblioteca nova é escolha dele. Hoje: o OpenAPI 3.0 e 3.1 sai com o `smallrye-open-api-core`, que o `process` já traz (medido); o exemplo de JSON e o Postman, com o Jackson que já existe. O Swagger 2 e o WSDL 1.1 esperam a resposta dele: desenhe os dois como adaptadores da mesma porta, sem escolher a biblioteca, e diga o que muda em cada opção (a evidência está em "Pergunta ao mantenedor" e em "Leitor de OpenAPI, medido", no `plans/backend/13-relatorio-de-decisoes.md`).

## Leia inteiros

- a issue, em `tmp/bpmn-13/pacote-b/186.md` da worktree `.claude/worktrees/GH-185` (somente leitura), a proposta de escopo (`plans/backend/13-levantamento/proposta-de-escopo.md`, a parte dos contratos) e a fatia F8 de `plans/backend/13-partes/01-mensagens-sinais-erros.md` (seções 3, 4 e 5, e os requisitos);
- os retornos `retorno-185-nucleo.md` (em especial "Contratos para o painel e para a F8") e o pedido `pedidos/f7-painel.md`;
- o conversor de JSON Schema da outra sessão, em `.claude/worktrees/GH-234/plans/backend/13-levantamento/retornos/retorno-14-2-servico.md` e em `packages/process-document` daquela worktree (somente leitura; ele entra na `main` antes desta fatia);
- o código das declarações, do catálogo de atividades (`packages/contracts/activities/`), da conexão do workspace (`integration`), do `activity-worker` (em especial `internal/httpcall` e a proteção de destino) e da aba "Interfaces" do painel;
- os ADRs 0019, 0044, 0054 e 0057, as rules de `.agents/rules` e o guia `docs/guides/observabilidade-de-recurso-novo.md`.

## O que o desenho responde

1. **O modelo do vínculo**: onde ele mora no documento, o JSON com exemplo, a leitura e a escrita estritas, a validação, a forma canônica (o hash das versões publicadas não muda) e a relação com o `EndPoint` e com a conexão do workspace. Segredo nunca entra no documento.
2. **A execução**: como a tarefa automatizada que escolheu uma operação importada chama o serviço. A atividade `http.request` de hoje recebe `path` e `body` como texto, sem cabeçalho nem parâmetro de consulta. Compare, com o que cada opção ganha e perde: montar esses textos por expressão no próprio bloco; estender a atividade; ou uma atividade nova que recebe a operação, os parâmetros e o corpo estruturados e devolve a resposta estruturada. Recomende uma, com a compatibilidade das versões publicadas.
3. **O SOAP**: a atividade `soap.call`, com o envelope pela biblioteca padrão do Go, a falha SOAP como erro da operação e a mesma proteção de destino.
4. **O importador**: a porta do leitor, o que cada formato entrega, os limites (tamanho do arquivo, quantidade de operações, referências externas barradas), o que é recusado e o que vira aviso com lista na tela, e a reimportação do mesmo contrato sem duplicar declarações nem quebrar referência.
5. **A rota e a tela**: o caminho da rota, a passagem pelo BFF, a permissão, os estados da tela (carregando, vazio, erro), a escolha das operações antes de gravar e o que a pessoa vê depois.
6. **A observabilidade**, pelo guia: linhas, medidas e rastros, com o que nunca é registrado.
7. **As camadas e a ordem**: a lista de arquivos por camada (núcleo, API, worker, BFF, painel, e2e), o que já dá para construir sem a resposta das bibliotecas, os testes, e um serviço de teste para a conferência no Floci.
8. **Os requisitos da F8**: cada um com o que o fecha; o que o corte tirou, com o destino dele.
9. **As decisões**: cada ponto em aberto com opções, recomendada, porquê e fonte.

## Regras

- Nada deduzido nem suposto: cada afirmação sobre o código leva arquivo e linha; o que não der para conferir vai como "não conferido".
- Só recurso que a pessoa usa pela tela; nada conceitual. Reusar antes de construir.
- Português do Brasil com acentuação correta; nomes de código em inglês; nenhuma menção a IA, assistente, agente ou ferramenta de geração; nenhum caminho da máquina no arquivo.
- NÃO rode gradle, nx, pnpm nem teste. NÃO abra subagentes. NÃO grave commit nem abra issue. NÃO chame ferramenta `mcp__serena__*`. A saída do terminal é cortada acima de uns 4 KB: leia por faixas.
- Encerre só com o desenho gravado em `plans/backend/13-partes/01b-importacao-de-contratos.md` da sua worktree, e devolva um resumo de até 30 linhas com as decisões que mudam escopo ou pedem o mantenedor.
