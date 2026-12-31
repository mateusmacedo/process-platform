# R5 (#279, frontend): tela do ajuste assistido

Leia `../desenho-regras-e-teste.md` inteiro, `regras-comuns.md` e a entrada 126 do relatório `../../GH-275-relatorio-de-decisoes.md`. A worktree é a GH-279.

Leia também `../retornos/frontend-279c.md`, `../retornos/frontend-279r4.md`, `../retornos/qa-279r3.md`, o `AGENTS.md` do backoffice, a rule `nextjs-16` e as telas de `processos/description/**` que já existem: o ajuste reusa os ganchos e os componentes dela (espera, chegada das partes, parar, cancelar, retomar, perguntas), sem copiar.

**Arquivos**: `processos/assisted-rule/*.tsx` e os ganchos `.ts` ao lado, `branch-editor.tsx`, `visibility-settings.tsx`, `block-fields.tsx` e os editores de prazo que o desenho 2.7 cita, `description/proposal-panel.tsx` (nome `prazos`), e o que for preciso extrair de `processos/description/**` para reusar. Nada de teste.

**Fazer**: o componente `AssistedRule` nos três pontos (ramo, campo e prazo), com todos os estados da tabela 2.7 menos o "Testar antes de aplicar" (parte 5). O retorno do modelo aparece à medida que chega. Aplicar é um passo só do histórico e não grava. Só aparece com `processes:update` e a chave da IA ligada. Função com até 80 linhas; acessível por teclado, com foco e anúncio como na descrição.

**Retorno**: `../retornos/frontend-279r5.md`.

**Acréscimo (entrada 128)**: implemente também o contrato de `279-r4b-qa.md` (`activityResult` e `declarations` em `materialize`, `applyRule`, `currentRule` e `proposedRule`), passando os dois a partir da tela, nos três pontos do ajuste e na descrição. Para isso a sua lista ganha `processos/description/model/**` e `processos/assisted-rule/model/**` (menos os testes). O `qa-279r4b` escreve os testes ao mesmo tempo: rode-os quando existirem, antes do retorno. Comece pela tela.
