<h1 align="center">Bambua</h1>

<p align="center"><b>Seu dinheiro, claro e em ordem.</b><br>
Um app de finanças pessoais para Android: simples de usar, completo e de código aberto. Funciona sem internet.
O Bambua começou como um fork do app de finanças pessoais de Hanry Franco (H3yK0),
e desde então foi renomeado, reformulado e ampliado para a marca Bambua.</p>

<p align="center">
  <a href="../../README.md">English</a> ·
  <b>Português</b> ·
  <a href="README.es.md">Español</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.it.md">Italiano</a> ·
  <a href="README.ja.md">日本語</a> ·
  <a href="README.ko.md">한국어</a> ·
  <a href="README.zh-CN.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="../../fastlane/metadata/android/pt-BR/images/phoneScreenshots/1.png" width="19%" alt="Início">
  <img src="../../fastlane/metadata/android/pt-BR/images/phoneScreenshots/2.png" width="19%" alt="Registro rápido">
  <img src="../../fastlane/metadata/android/pt-BR/images/phoneScreenshots/6.png" width="19%" alt="Saldito">
</p>

> Atribuição: baseado no projeto de Hanry Franco (H3yK0), licenciado sob AGPL-3.0. Veja o [NOTICE](../../NOTICE).
> Esta tradução foi feita com ajuda de IA. Se algo soar estranho no seu idioma, [abra uma issue](https://github.com/DR-Vexhive-SG/bambua/issues).

## O que ele faz

- **Registre digitando ou falando.** Digite ou diga "almoço 12,50 no débito" ou "tv 500 em 10 parcelas no cartão de crédito". O Bambua entende o valor, a categoria, a conta, a data e as parcelas. Você só confere e salva.
- **Previsão de fim de mês.** Veja quanto deve sobrar no seu ritmo atual e quanto pode gastar por dia.
- **Contas e transferências.** Dinheiro em espécie, bancos e carteiras em um só lugar, com transferências entre contas (a "caja" da v0.1).
- **Exportação CSV** em um formato fixo (a interface com o sistema Coach): `Fecha;Tipo;Descripción;Categoría;Cuenta;Destino;Tarjeta;Cuota;Importe;Nota;Deuda`.
- **Importação de extratos bancários.** OFX, CSV, planilha (XLSX) ou PDF: você confere a lista antes de qualquer coisa entrar.
- **Consentimento na primeira abertura** (Lei 1581 da Colômbia, de proteção de dados pessoais, o habeas data): a introdução explica o que fica no celular e o que o Saldito envia se você ativá-lo, e pede consentimento explícito, com um interruptor de "tom colombiano" (próximo-neutro por padrão).
- **Saldito, seu assistente de dinheiro (opcional).** Pergunte com suas palavras e ele propõe as alterações; nada é gravado até você confirmar na tela, onde vê qual conta, categoria ou transação cada alteração afeta. Ele fica desligado até você ligá-lo. Plano gratuito: 2 propostas por dia. Saldito Pro: 10 por dia, como assinatura no Google Play.
- **Cartões de crédito, dívidas, planejamento, orçamentos, metas e investimentos**, tudo herdado do da base original.
- **10 idiomas e a sua moeda.** Inglês, português, espanhol, francês, alemão, italiano, japonês, coreano, chinês e hindi.
- **Material You**, temas claro e escuro e animações suaves.

## Privacidade

- Seus dados financeiros ficam no seu celular. **A única parte do app que usa internet é o Saldito, e só se você ligá-lo.**
- **O que o Saldito envia:** o que você digita para ele e um resumo agregado das suas finanças (estado, meses de cobertura, saldo e renda da semana, sequência de dias), os nomes das suas categorias e metas e o tipo de cada conta. Nunca envia os nomes das suas contas ou cartões, nem as suas transações, nem as suas anotações. O servidor do Bambua processa isso com um provedor de modelo de IA e não guarda nada: só contadores de uso, por 30 dias.
- Sem cadastro, sem anúncios, sem rastreamento, sem analítica. A biblioteca do Google Play Billing usada na assinatura Pro é compilada sem o registro de uso dela, que de outro modo reportaria ao Google.
- Bloqueio com digital, rosto ou o bloqueio de tela do celular.
- **Backup automático** em uma pasta do celular ou na sua nuvem, diariamente, semanalmente ou mensalmente.
- O registro por voz usa o reconhecedor de voz instalado no seu dispositivo, só depois de você concordar na tela. Digitar sempre funciona.
- O Bambua organiza, analisa e recomenda hábitos. **Ele não concede crédito e não substitui um contador ou assessor financeiro.**

## Compilar a partir do código-fonte

Requisitos: JDK 21 e o SDK do Android (plataforma 36).

```bash
./gradlew assembleDebug      # APK de debug
./gradlew assembleRelease    # APK de release (sem assinatura se não houver keystore)
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # testes automatizados, executados de verdade
```

(O `testDebugUnitTest` simples costuma responder "up-to-date" ou "from cache" sem executar nada.)

Pacote: `com.bambua.app`. Licença: [AGPL-3.0](../../LICENSE): o código-fonte do Bambua deve permanecer público sob a AGPL-3.0. Para assinar com a sua própria chave, crie `keystore/keystore.properties` com `storeFile`, `storePassword`, `keyAlias` e `keyPassword` (nunca publicados).

### Como o código está organizado

| Pasta | Conteúdo |
|---|---|
| `domain/` | Regras sem Android: saldos, previsão, fluxo do dinheiro, o intérprete de frases e a exportação CSV do Coach (`CoachCsv.kt`) |
| `importer/` | Leitura de extratos (OFX, CSV, XLSX, PDF) |
| `data/` | Banco de dados (Room), configurações, backup, categorias padrão, cliente do Saldito |
| `ui/` | Telas em Jetpack Compose com Material 3 (consentimento da introdução, Saldito e sua folha de confirmação) |
| `notify/` | Lembretes (WorkManager) |

Os documentos do projeto original (PRD, guia visual, importação de extratos) estão em [docs/](../), escritos em português.

O motor de IA do Saldito não está neste repositório: o app só fala com o servidor do Bambua, que guarda a chave do provedor do modelo. Os prompts e o servidor são o componente proprietário do operador.

## Licença

Copyright © 2026 Hanry Franco (código original). Modificações © 2026 o operador do Bambua.

Este programa é software livre: você pode redistribuí-lo e/ou modificá-lo sob os termos da [GNU Affero General Public License](../../LICENSE) publicada pela Free Software Foundation, seja a versão 3 da Licença ou (a seu critério) qualquer versão posterior. Ele é distribuído na esperança de que seja útil, mas **sem qualquer garantia**.

### Componentes de terceiros

O código-fonte deste repositório é AGPL-3.0. O APK publicado no Google Play também vincula a **Google Play Billing Library** (© Google LLC, sob a licença proprietária Android Software Development Kit License), usada apenas para a assinatura opcional Saldito Pro. Ela não faz parte do código do Bambua e não está neste repositório: o Gradle a baixa na hora da compilação. O registro de uso dela, que reporta o uso da API ao Google, fica fora da compilação. Detalhes no [NOTICE](../../NOTICE).
