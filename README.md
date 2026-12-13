# ☕ Coffeedar

Seu diário de cafés — aquele grupo do WhatsApp virou app.

Cada lugar que você visita (cafeteria, padaria, restaurante...) vira um registro
com **foto, o que você pediu, o que achou, nota, localização** e — o mais
importante — **se você voltaria ou não**.

Tudo fica **offline, no seu celular**. Nenhum dado é enviado para lugar nenhum.

## O que dá pra fazer

- 📸 **Fotos** — tirar na hora pela câmera ou escolher da galeria (várias por lugar)
- ☕ **O que eu pedi** — capuccino, pão de queijo, o que for
- 💭 **O que eu achei** — texto livre pras suas impressões
- ⭐ **Nota de 1 a 5 estrelas**
- 💚 **Eu voltaria?** — Voltaria / Talvez / Não voltaria
- 📍 **Localização** — botão "usar minha localização" pega o GPS e tenta descobrir o
  endereço; depois é só tocar em "Abrir no mapa" pra achar o lugar de novo
- 💰 Quanto custou e a data da visita
- 🔎 **Busca e filtros** — procure por nome, pedido ou anotação; filtre pelos lugares
  que valem a volta
- 📤 **Compartilhar** — manda o resumo + foto direto no WhatsApp
- 📥 **Importar a conversa do WhatsApp** — exporte o grupo com mídia e o app lê o `.zip`
  direto no celular, separa cada post (foto + o que você escreveu) e já cria as visitas
- 💾 **Backup** — exporta tudo num arquivo JSON e importa de volta quando trocar de celular

## Como trazer o histórico do grupo do WhatsApp

1. No WhatsApp: abra o grupo → toque no **nome do grupo** → role até o fim →
   **Exportar conversa** → **Incluir mídia**
2. Salve o `.zip` no celular (Arquivos, Downloads, Drive — onde preferir)
3. No Coffeedar: menu **⋮** → **Importar conversa do WhatsApp** → escolha o `.zip`
4. O app mostra **o que entendeu de cada post** — confira o nome do lugar, desmarque o
   que não for café e toque em **Importar**

O que o app tenta adivinhar de cada post: nome do lugar (primeira linha), o que você
pediu ("pedi...", "tomei...", "comi..."), nota (`4/5`, `nota 8`, ⭐⭐⭐⭐), preço (`R$ 25`),
tipo do lugar (padaria, doceria, bar...) e o veredito ("voltaria", "não volto", "nunca mais").
O texto completo vai para "o que eu achei", e nada é salvo antes de você confirmar —
depois dá para editar cada visita normalmente.

> Se o grupo tiver mais gente, o app detecta quem mais postou foto e já começa por essa
> pessoa; dá para trocar de autor na própria tela de revisão.

## Como instalar o APK no celular

O APK é gerado automaticamente pelo GitHub Actions a cada push.

1. Abra a aba **Actions** deste repositório no GitHub
2. Clique na execução mais recente do workflow **Build APK**
3. Baixe o artefato **coffeedar-apk** (é um `.zip`)
4. Descompacte e transfira o `app-debug.apk` para o celular
5. No celular, abra o arquivo e permita **"instalar de fontes desconhecidas"**
   quando o Android perguntar

> O APK é assinado com a chave de debug do Android — perfeito para uso pessoal.
> Para publicar na Play Store seria preciso uma chave de release própria.

## Rodar/compilar localmente

Precisa do Android Studio (ou do Android SDK + JDK 17):

```bash
./gradlew assembleDebug
# APK em app/build/outputs/apk/debug/app-debug.apk
```

## Como foi feito

- **Kotlin** + **Jetpack Compose** (Material 3), tema com cara de café
- Dados guardados em um único **JSON** no armazenamento privado do app; fotos em
  `filesDir/fotos` — sem servidor, sem conta, sem internet
- Localização via `LocationManager` + `Geocoder` do próprio Android (sem Google Play Services,
  sem chave de API)
- `minSdk 24` (Android 7.0) · `targetSdk 34`

### Estrutura

| Arquivo | O que faz |
| --- | --- |
| `Model.kt` | O registro de uma visita (`Visit`) e o veredito |
| `VisitStore.kt` | Salva/carrega o JSON, gerencia fotos e backups |
| `VisitViewModel.kt` | Estado da tela, busca e filtros |
| `WhatsAppImport.kt` | Lê o `.zip` exportado, interpreta a conversa e sugere as visitas |
| `ImportScreen.kt` | Tela de revisão antes de importar |
| `ListScreen.kt` | Lista dos lugares, busca, filtros e resumo |
| `DetailScreen.kt` | Detalhe da visita, mapa, compartilhar, excluir |
| `EditScreen.kt` | Formulário de novo/editar café |
| `Theme.kt` | Cores e tipografia |
