# Pedido ao backend: revisões e conjuntos de exemplo no `process` (pacote 2, passos B1 e B2)

Leia antes `regras-comuns.md`, `../desenho-pacote-2.md` (seções 2.1, 2.2, 3, 5 e 6), os três retornos `../retornos/simulacao-*.md` e as entradas 78 e 79 do relatório.

## Fazer

1. **Revisões** (`DraftRevisionsResourceTest`, 15 vermelhos): página com `nextCursor` e `restoredFrom`, leitura de uma, volta que cria revisão nova com chave e `If-Match`, comparação com `r<número>`.
2. **Conjuntos de exemplo** (`SampleSetsResourceTest`, 18 vermelhos): as cinco rotas, com os limites e erros da seção 2.1, a reserva do nome por `Names.key`, o contador na condição da transação, o vencimento em 90 dias e as linhas `Sample set …`, sem nome nem valores.
3. O fixture em memória da porta nova é seu (`src/testFixtures` e o bean de teste ao lado dos outros), com a limpeza em `ResourceTestBase`, no molde dos que existem.
4. Rota nova entra em `OpenApiResponsesTest`, `PermissionMatrixTest` e onde mais uma matriz de cobertura a exigir: só a linha nova, sem mudar as outras.
5. Apagar `IdempotencyKey` e `Receipt` do serviço (o qa tira os casos do `ProcessModelTest`).

## Arquivos

Seus: `src/main` de `apps/backend/process` e de `core`, e só os arquivos novos ou as linhas dos itens 3 e 4 nos testes. O qa edita ao mesmo tempo `Dynamo*Test`, `ProcessModelTest`, `MockedDynamo` e os testes novos do núcleo: não toque neles. `serverless.yml` e `build.gradle` são do devops: liste no retorno o que precisam. Retorno: `../retornos/simulacao-backend-2.md`.
