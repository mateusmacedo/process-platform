# Operação assistida, parte 1 (#276): base

Issue: [#276](https://github.com/mateusmacedo/process-platform/issues/276) | Mãe: [#275](https://github.com/mateusmacedo/process-platform/issues/275) | Pontos: 13 | Prioridade: P1 | Depende de: nada | Libera: partes 2, 3 e 6 | Plano geral: [GH-275-operacao-assistida.md](../GH-275-operacao-assistida.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026, `main` em `4dcfaefb8`)

- Não há código de assistência: `git grep` por `assisted_operations`, `langchain`, `anthropic`, `openai` e `bedrock` não acha nada no código.
- O `access` não guarda configuração por espaço: o espaço é `Workspace(id, name, version, deleted)`, e o `PATCH /workspaces/{id}` só renomeia (`apps/backend/access/openapi/openapi.yaml`).
- O BFF tem as rotas de cada serviço em `apps/backend/backoffice-bff/cmd/backoffice-bff/` (`relay_routes.go`), conferidas contra o OpenAPI do serviço dono, e espera 10 s por serviço (`main.go`). A função dele e as das APIs têm 29 s (`serverless.yml`). O endereço de cada serviço vem do SSM (`<serviço>/api/base-url`).
- Já existem consumidores de fila em Lambda em `access`, `board`, `integration`, `run` e `task` (`apps/backend/<serviço>/consumer`), que servem de modelo.
- Serviço novo nasce do gerador `pnpm nx g ./tools/serverless:service-java <nome>`, e lib nova, do `lib-java` do mesmo plugin. O código que dois serviços compartilham fica em `packages/` (ADR 0024).
- Tabela, fila e DLQ são do Terraform (`infra/terraform/envs/local/data`, módulos `dynamodb-table`, `sqs-queue` e `ssm-contract`). As APIs são implantadas antes do `infra-local-backoffice`, que lê o `base-url` de cada uma.
- A tela do espaço fica em `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/`, com `workspace-rename.tsx` e `directory-panel.tsx`, para quem tem `workspace:manage`.
- O último ADR é o 0064. Ele é o precedente do desenho: o serviço lê e propõe, e quem grava é o rascunho, depois da escolha da pessoa.

## Passos

- [x] 1.1 Conferir a base na revisão de trabalho: os caminhos acima, o número livre do ADR e a versão do Quarkus. Pronto quando o que mudou desde 29/12 está no Registro do plano geral.
- [x] 1.2 ADR 0065, com a lib de inferência compartilhada, e a label `area:assistance` na rule `github-tracking` e no `.github/labeler.yml`. Pronto quando `node tools/ai/check-instructions.mjs` passa e a label existe no repositório.
- [x] 1.3 Contrato da sugestão no núcleo: intenções, base, operações, perguntas, exemplos, explicação e estados, em forma plana, com campo vazio permitido, sem união na raiz, sem mínimo e máximo e sem recursão. Pronto quando o OpenAPI do serviço o descreve e os testes do núcleo cobrem cada recusa.
- [x] 1.4 Criar a lib de inferência em `packages/`, pelo gerador `lib-java`, com a porta e o adaptador determinístico, separando a porta dos adaptadores. Gerar o serviço `assistance` e montar o núcleo sobre a porta da lib, com a porta de permissões (consulta ao `access` com o token da pessoa) e os casos de uso de criar, ler e cancelar. Pronto quando os testes do núcleo passam sem dependência de fornecedor nem do LangChain4j.
- [x] 1.4.1 Contexto enviado ao fornecedor: incluir as instruções das tarefas e as descrições dos ramos, por decisão do mantenedor (entrada 68 do relatório). Pronto quando os testes do núcleo provam o que sai e o que nunca sai em cada intenção.
- [x] 1.4.2 Contorno de aprovação: trocar a recusa por um aviso na sugestão, com a aprovação contornada identificada, para a tela pedir a confirmação da pessoa (entrada 69 do relatório). A remoção continua recusada. Pronto quando os testes do núcleo cobrem os dois casos e o contrato descreve o aviso.
- [x] 1.4.3 Permissão de ver e cancelar a sugestão de outra pessoa: no catálogo do `access`, no núcleo do `assistance`, no BFF e na tela de papéis, por decisão do mantenedor (entrada 70 do relatório). Pronto quando um papel sem ela só alcança as próprias sugestões e um papel com ela alcança as do espaço, com teste em cada camada.
- [x] 1.4.4 Pedido sem seleção: aceitar a mudança em bloco existente e devolver, para cada um, o antes e o depois, por decisão do mantenedor (entrada 71 do relatório). Com seleção, a mudança fora dela continua recusada. Pronto quando os testes do núcleo cobrem os dois casos e o contrato descreve a diferença.
- [x] 1.4.5 Ferramentas de leitura para a IA (entrada 74 do relatório): a porta de inferência aceita ferramentas, cada uma um decorador de um serviço de aplicação, com número máximo de chamadas por sugestão. Ponto a resolver no desenho: o consumidor da fila não tem o token da pessoa (entrada 19), e a ferramenta precisa respeitar a permissão dela. ADR 0065 revisto. Pronto quando o adaptador determinístico exercita uma ferramenta, e os testes cobrem o campo proibido, o excesso de chamadas e o teto de gasto.
- [x] 1.5 Terraform: tabela de sugestões com validade, configuração por espaço, fila, DLQ e os parâmetros no SSM canônico. Pronto quando o `validate` e os testes do módulo passam.
- [x] 1.6 API e consumidor: criar (lê o contexto autorizado, grava e enfileira só o identificador), ler, cancelar e a configuração do espaço, com os limites de tempo, tamanho, tentativas e gasto, o teto de 3 pedidos abertos por pessoa e espaço (`429 too_many_suggestions`, no item `OPEN#<pessoa>` do desenho) e com a lista dos campos que cada intenção pode mandar ao fornecedor. Pronto quando os testes da aplicação, com massa própria, cobrem a chave desligada, cada limite, o cancelamento, a validade, o identificador de outro espaço e o campo fora da lista.
- [x] 1.7 BFF: rotas num arquivo próprio, cliente do serviço, prazo medido na partida a frio e conferência contra o OpenAPI. Pronto quando o `go test` do BFF passa.
- [x] 1.8 Painel: cliente da API em `src/shared`, o cartão "Operação assistida" na página do espaço e os estados. Pronto quando os testes de unidade e o e2e, com o serviço simulado contra o OpenAPI, passam.
- [x] 1.9 Observabilidade: a linha por sugestão, as medidas, o consumidor da fila, o painel e o alerta, pelo guia de recurso novo. Pronto quando cada sinal tem teste e o guia diz onde vê-lo.
- [x] 1.10 Documentação: README e `AGENTS.md` do serviço, guia da API do painel, ordem de implantação e mapa de `docs/`. Pronto quando as checagens de texto passam.
- [x] 1.11 Checagens locais, PR em rascunho, esteira verde e merge; depois, implantação no Floci e conferência pela tela. Pronto quando a #276 fecha com a prova de cada critério. **Registro (31/12/2026)**: #276 fechada pelo PR #370, com `Checks`, `E2E` e `Análise` verdes. Conferido no Floci pela tela: espaço, papéis, fornecedor do espaço, ligar e desligar.

## Riscos e o que conferir

- **Partida a frio**: o pedido passa por três funções (`assistance`, `access` e o serviço lido). O prazo do BFF precisa cobrir isso e ficar abaixo dos 29 s da função dele.
- **Contrato**: a prova da parte 2 pode pedir mudança num contrato já em uso (entrada 4 do relatório).
- **Tamanho do contexto**: o item do DynamoDB tem limite de 400 KB, e o contexto guardado precisa de recorte por finalidade.
- **Token da pessoa**: não entra na fila nem na tabela (entrada 19 do relatório, a confirmar no ADR).
