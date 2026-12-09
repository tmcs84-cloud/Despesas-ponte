# Controlo de Horas

Aplicação Android para registar as horas trabalhadas e o que falta receber. Guarda tudo na folha
**Controlo de Horas**, no Google Drive.

## O que faz

- **Calendário do mês**: os dias trabalhados aparecem com as horas e uma cor:
  verde quando está pago, laranja quando está pago em parte e vermelho quando está por pagar.
- **Total do dia, da semana e do mês**: horas, valor a receber, recebido e o que falta receber.
- **Cada dia**: dois relógios, um para a manhã e outro para a tarde, com entrada e saída. A hora de almoço não conta.
  Podes usar só um deles, ou meter só o total de horas (por exemplo 1 hora).
- **Pagamento**: valor por hora (por defeito 10 €), o valor do dia (ex.: 5 h × 10 € = 50 €),
  quanto recebeste (botão **Pago tudo**) e quanto falta.
- **Marcar o mês todo como pago**, com um botão.

## Onde fica tudo no Drive

```
Controlo de Horas/
├── Controlo de Horas                 (a folha: Registos, Resumo e Definições)
└── ⚠️ Não mexer nem apagar/          (o script que liga a aplicação à folha)
```

O script cria esta pasta e a folha sozinho da primeira vez.

## 1. Ligação à folha (uma vez)

1. Abre https://script.google.com com a conta tmcs84@gmail.com e carrega em **Novo projeto**.
2. Apaga o que lá estiver, cola o conteúdo de `apps-script/Code.gs` e guarda.
3. Escolhe a função **configurar** e carrega em **Executar**. Aceita as autorizações
   (em "A Google não validou esta app" carrega em *Avançadas* e depois em *Aceder*).
   No **Registo de execução** aparece a **CHAVE SECRETA**.
4. **Implementar** > **Nova implementação** > **Aplicação Web**:
   - Executar como: **Eu**
   - Quem tem acesso: **Qualquer pessoa**

   Copia o **URL** (acaba em `/exec`).

## 2. Instalar a aplicação

Abre no Chrome do telemóvel:
https://github.com/tmcs84-cloud/Despesas-ponte/releases/download/horas/ControloHoras.apk

## 3. Primeira vez

Cola o **URL** e a **chave secreta** e carrega em **Testar e guardar**.
