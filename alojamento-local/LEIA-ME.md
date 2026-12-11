# Alojamento Local — O Nosso Bairro

Aplicação Android ligada à folha **Controlo Alojamento Local - O Nosso Bairro** (pasta "Alojamento Local" do Google Drive).

## O que faz

- **Ao abrir**, mostra a próxima reserva: a data, quanto falta ("amanhã", "daqui a 25 dias"), o titular, os hóspedes, as noites e a plataforma. Se houver alguém em casa, também aparece, com o dia em que sai.
- **Início**: quem está em casa, a próxima reserva, as reservas por comunicar ao SIBA e as seguintes.
- **Reservas**: criar, alterar e apagar reservas, com até 6 hóspedes e a foto do documento de cada um.
- **SIBA**: nos hóspedes estrangeiros aparecem os botões **Copiar dados** e **Abrir o SIBA** (https://siba.ssi.gov.pt/) e a caixa "Já comuniquei ao SIBA".
- **Calendário**: o ano inteiro, mês a mês. Entrada a verde, dias ocupados a verde-claro, saída a amarelo; dia em que sai um e entra outro aparece meio amarelo, meio verde. Toca num dia para ver as reservas (ou criar uma nova nesse dia).
- **Despesas**: registar e alterar despesas.
- **Resumo**: totais de qualquer ano, com setas para mudar de ano.

As contas (noites, comissão, IVA, líquido) continuam a ser feitas pelas fórmulas da folha. A aplicação só escreve nas colunas que se preenchem à mão.

## Alertas das reservas

- **Entradas e saídas:** alerta no próprio dia e nos 4 dias antes.
- **SIBA:** reservas com hóspedes estrangeiros por comunicar, a partir do dia da entrada até marcares "Já comuniquei ao SIBA".
- Na aplicação aparece um **sininho** com o número de alertas na barra de cima, a secção **Alertas** no Início e um sininho em cada reserva.
- No telemóvel aparece uma **notificação com som e vibração às 10h**, uma por alerta e uma vez por dia. Na primeira vez, aceita "Permitir notificações".

## Hóspedes

Ao criar uma reserva aparece só o hóspede 1. Depois de escreveres o nome, aparece o botão **Acrescentar outro hóspede** (até 6). Os hóspedes já preenchidos ficam numa linha: toca para os abrir.

## Onde fica cada coisa no Drive

```
Alojamento Local/
├── Controlo Alojamento Local - O Nosso Bairro      (a folha)
├── Alojamento Local - Identificação dos hóspedes/  (uma pasta por reserva, com as fotos dos documentos)
└── ⚠️ Não mexer nem apagar/                         (o script que liga a aplicação à folha)
```

## 1. Ligação à folha (uma vez)

1. Abre https://script.google.com com a conta tmcs84@gmail.com e carrega em **Novo projeto**.
2. Apaga o que lá estiver, cola o conteúdo de `apps-script/Code.gs` e guarda.
3. Escolhe a função **configurar** e carrega em **Executar**. Aceita as autorizações
   (em "A Google não validou esta app" carrega em *Avançadas* e depois em *Aceder*).
   No **Registo de execução** aparece a **CHAVE SECRETA**. O script muda-se sozinho para a pasta "⚠️ Não mexer nem apagar".
4. **Implementar** > **Nova implementação** > **Aplicação Web**:
   - Executar como: **Eu**
   - Quem tem acesso: **Qualquer pessoa**

   Copia o **URL** (acaba em `/exec`).

## 2. Instalar a aplicação

Abre no Chrome do telemóvel:
https://github.com/tmcs84-cloud/Despesas-ponte/releases/download/alojamento/AlojamentoLocal.apk

## 3. Primeira vez

Cola o **URL** e a **chave secreta** e carrega em **Testar e guardar**.
