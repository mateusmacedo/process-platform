# Política de segurança

## Como reportar uma vulnerabilidade

Não abra issue pública para uma vulnerabilidade. Use o reporte privado do GitHub: na aba **Security** do repositório, **Report a vulnerability** (ou direto em <https://github.com/mateusmacedo/process-platform/security/advisories/new>). O aviso fica visível só para quem reportou e para o mantenedor.

Inclua no aviso:

- o que é afetado: serviço, rota, tela do painel, workflow ou dependência;
- como reproduzir, passo a passo;
- o impacto que você espera;
- uma sugestão de correção, se tiver.

## O que esperar

- A conversa acontece no próprio aviso, onde o mantenedor confirma o recebimento, pede o que faltar e combina a correção.
- A correção entra na `main` por PR, como qualquer mudança, e o advisory é publicado depois dela, com crédito a quem reportou, se a pessoa quiser.
- Só a `main` recebe correções.

## Ferramentas ligadas no repositório

| Ferramenta                          | O que faz                                                                                                                                                                 |
| ----------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Secret scanning com push protection | Detecta segredo no código e recusa o push que traz um                                                                                                                     |
| Alertas do Dependabot               | Avisam de dependência com vulnerabilidade conhecida; as atualizações são do Renovate                                                                                      |
| CodeQL (`codeql.yml`)               | Analisa Java, Go, JavaScript, TypeScript, Python e os workflows do GitHub Actions a cada PR, nas linhas alteradas, e na `main` inteira, a cada merge e uma vez por semana |
| Reporte privado de vulnerabilidade  | O canal desta página                                                                                                                                                      |
