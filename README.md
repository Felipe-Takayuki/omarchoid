# OmaLauncher

**OmaLauncher** é um launcher Android minimalista de lista vertical focado em uso com uma mão (inspirado na ergonomia de launchers minimalistas como o Niagara Launcher), combinado com a identidade visual, as paletas de cores e o fluxo rápido estilo terminal/Waybar/Walker do **Omarchy**.

---

## Download (APK)

Você pode baixar o APK pronto para instalar diretamente pela página de **Releases** do GitHub:

- **[Baixar OmaLauncher v0.1.0 (APK)](https://github.com/Felipe-Takayuki/oma_launcher/releases/latest/download/OmaLauncher-v0.1.0.apk)** · [Ver todas as releases](https://github.com/Felipe-Takayuki/oma_launcher/releases)
- **Requisitos**: Android 8.0+ (API 26+)
- **Observação**: o APK de release (`5.3 MB`, otimizado com R8) está assinado com a chave de desenvolvimento para instalação direta (*sideload*).

---

## A Ideia

A maioria dos launchers Android ou aposta em grades pesadas de ícones e widgets, ou entrega um visual minimalista genérico sem personalidade. O objetivo do **OmaLauncher** é trazer para o celular a mesma sensação limpa, responsiva e coerente de um ambiente **Omarchy** no desktop:

- **Foco e velocidade com uma mão**: tela inicial enxuta com relógio/status estilo Waybar no topo, lista vertical de aplicativos favoritos e barra alfabética lateral (*scrubber* `★`, `A–Z`, `#`) com animação em onda e feedback tátil para alcançar qualquer app com o polegar.
- **Identidade visual Omarchy nativa**: tipografia monoespaçada (**JetBrains Mono**), bordas finas, cantos configuráveis (`Sharp 0dp`, `Crisp 4dp`, `Soft 10dp`) e **29 temas pré-empacotados** com paletas e wallpapers convertidos em `.webp`, além de importação direta de arquivos `colors.toml` do Omarchy.
- **Ícones coerentes com o tema**: 3 modos de exibição — **Omarchy Tinted** (dessaturado com tintagem na cor `accent` do tema), **Original Icons** e **Terminal Text-Only** (apenas iniciais monoespaçadas sem ícone gráfico).
- **Busca e comandos rápidos estilo Walker/Rofi**: overlay instantâneo com busca *fuzzy* tolerante a acentos, calculadora aritmética inline e comandos prefixados por `:` para trocar tema, modo de ícone, wallpaper ou abrir configurações sem navegar por menus.
- **Notificações inline**: integração via `NotificationListenerService` exibindo prévias e contagem diretamente nos apps da Home, com suporte a abrir ou dispensar sem puxar a cortina do sistema.
- **Sincronização de papel de parede do sistema**: aplica o wallpaper do tema ativo (com *scrim* escuro para legibilidade) também no sistema (`FLAG_SYSTEM`) e na tela de bloqueio (`FLAG_LOCK`), evitando que o fundo da tela de apps recentes ou do bloqueio fique preso em um launcher anterior.

---

## Arquitetura e Parte Técnica

### Stack

- **Linguagem**: Kotlin
- **UI**: Jetpack Compose (`androidx.compose:compose-bom:2025.04.01`, Material 3, Foundation)
- **SDK**: `minSdk = 26` (Android 8.0), `compileSdk = 35`, `targetSdk = 35` (Android 15)
- **Build**: Android Gradle Plugin `9.1.1`, Kotlin Compose Plugin `2.2.21`, Java 17 bytecode target, otimização Release com **R8** (`isMinifyEnabled = true`, `isShrinkResources = true`)
- **Fonte embutida**: `JetBrains Mono` (`Regular` e `Bold`) em `app/src/main/res/font/`

### Estrutura do Projeto

```text
app/src/main/
├── AndroidManifest.xml
├── assets/
│   ├── omarchy_themes.json          # 29 paletas Omarchy empacotadas
│   └── wallpapers/*.webp            # Wallpapers otimizados por tema
├── res/
│   └── font/                        # JetBrains Mono (Regular & Bold)
└── java/com/omarchy/launcher/
    ├── MainActivity.kt              # Edge-to-edge, RoleManager (ROLE_HOME), navegação de superfícies
    ├── data/
    │   ├── AppRepository.kt         # Consulta de apps, BroadcastReceiver, cache em disco e ícones
    │   └── LauncherPreferences.kt   # SharedPreferences reativo via StateFlow
    ├── notifications/
    │   └── OmaNotificationListener.kt # NotificationListenerService + NotificationStore reativo
    ├── search/
    │   └── WalkerSearchEngine.kt    # Busca fuzzy, parser matemático e comandos ':'
    ├── theme/
    │   └── OmarchyTheme.kt          # Modelo OmarchyPalette, loader JSON e parser de colors.toml
    └── ui/
        ├── LauncherViewModel.kt     # LauncherController (estado unificado e WallpaperManager)
        ├── components/
        │   ├── OmarchyAlphabetScrubber.kt # Scrubber lateral com onda gaussiana e HUD flutuante
        │   ├── OmarchyAppIcon.kt          # Renderização TINTED / ORIGINAL / TERMINAL
        │   └── WalkerSearchOverlay.kt     # Overlay de busca rápida e paleta de comandos
        └── screens/
            ├── HomeScreen.kt              # Home de favoritos, All Apps, barra de status e menu de contexto
            └── ThemeAndSettingsScreens.kt # Seletor de temas, importador TOML e configurações
```

### Detalhes de Implementação

1. **Gerenciamento de Apps e Cold Start Rápido (`AppRepository.kt`)**
   - Consulta atividades `ACTION_MAIN` / `CATEGORY_LAUNCHER` via `PackageManager` (usando `ResolveInfoFlags` no Android 13+ / API 33+).
   - Escuta `ACTION_PACKAGE_ADDED`, `ACTION_PACKAGE_REMOVED`, `ACTION_PACKAGE_CHANGED` e `ACTION_PACKAGE_REPLACED` via `BroadcastReceiver` para atualizar a lista e invalidar ícones sem reiniciar o launcher.
   - Mantém cache em memória (`ConcurrentHashMap<String, ImageBitmap>`) com carregamento assíncrono em `Dispatchers.IO` e persistência da lista em disco (`oma_apps_cache.json`) para renderização imediata no cold start antes da varredura completa do `PackageManager`.
   - Normalização Unicode (`Normalizer.Form.NFD`) removendo diacríticos para ordenação alfabética e agrupamento por seção (`A–Z`, `#`).

2. **Motor de Temas Omarchy & Parser TOML (`OmarchyTheme.kt`)**
   - Carrega os 29 temas de `assets/omarchy_themes.json` em background, mantendo o tema ativo em cache (`cachedActiveThemeJson`) para evitar flash visual na inicialização.
   - Mapeia os tokens semânticos do Omarchy (`background`, `dark_background`, `darker_background`, `lighter_background`, `foreground`, `dark_foreground`, `light_foreground`, `bright_foreground`, `accent`, `selection`, `muted` e paleta ANSI) para um `CompositionLocal` (`LocalOmarchyPalette`) e `MaterialTheme` dinâmico.
   - Inclui `OmarchyThemeLoader.parseColorsToml(name, tomlText)` para importar temas personalizados colando diretamente um `colors.toml` do Omarchy.

3. **Busca Fuzzy, Calculadora e Comandos Walker (`WalkerSearchEngine.kt`)**
   - **Fuzzy ranking** em 4 níveis: match exato (`10.000`), prefixo (`5.000 - len`), substring com bônus de fronteira de palavra (`2.500 + 1.500`) e subsequência com bônus por caracteres consecutivos e início de palavra.
   - **Avaliador aritmético (`MathParser`)**: parser recursivo descendente seguro (sem `eval` ou reflexão) com suporte a `+`, `-`, `*`, `/`, `%`, sinais unários e parênteses (ativado por expressões diretas ou prefixo `=`).
   - **Comandos (`:`)**:
     - `:theme <nome>` / `:t <nome>` — abre o seletor ou troca o tema diretamente
     - `:icons <tinted|original|terminal>` — alterna o estilo dos ícones
     - `:wallpaper` / `:wall` — ativa/desativa o wallpaper na Home
     - `:settings` / `:config` — abre as configurações

4. **Scrubber Alfabético Lateral (`OmarchyAlphabetScrubber.kt`)**
   - Rail interativo (`★` + seções disponíveis) usando `detectTapGestures` e `detectVerticalDragGestures`.
   - Calcula deslocamento horizontal e escala via curva gaussiana (`exp(-distNorm * distNorm * 0.9f)`) diretamente em `graphicsLayer` para manter 60+ fps durante o arraste, acompanhado de um HUD flutuante com a letra selecionada e `HapticFeedbackType.TextHandleMove`.

5. **Notificações Inline (`OmaNotificationListener.kt`)**
   - `NotificationListenerService` que filtra notificações de resumo de grupo (`FLAG_GROUP_SUMMARY`) e serviços em primeiro plano (`FLAG_FOREGROUND_SERVICE`), ordena por `postTime` e agrupa por `packageName` em um `StateFlow`.
   - Permite disparar o `PendingIntent` original da notificação ou dispensá-la com `cancelNotification(key)`.

6. **Integração com Sistema Android (`MainActivity.kt`, `LauncherViewModel.kt`, `AndroidManifest.xml`)**
   - Declarado como `CATEGORY_HOME` com `launchMode="singleTask"`, `excludeFromRecents="true"` e `stateNotNeeded="true"`.
   - Solicita o papel padrão de Home via `RoleManager.ROLE_HOME` (Android 10+), com fallback automático para `ACTION_HOME_SETTINGS` / `ACTION_MANAGE_DEFAULT_APPS_SETTINGS` em ROMs como HyperOS/MIUI.
   - Sincroniza o papel de parede do sistema e da tela de bloqueio via `WallpaperManager.setBitmap(..., FLAG_SYSTEM or FLAG_LOCK)` aplicando uma camada semitransparente da cor `darkerBackground` do tema.
   - Permissões utilizadas: `QUERY_ALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`, `EXPAND_STATUS_BAR`, `VIBRATE`, `SET_WALLPAPER` e `SET_WALLPAPER_HINTS`.

---

## Como Compilar e Instalar

### Pré-requisitos
- JDK 21 (ou JDK 17+)
- Android SDK com API 35 (`compileSdk = 35`)
- Dispositivo Android (API 26+) conectado com depuração USB (`adb`)

### Build e Testes

```bash
# Executar testes unitários (WalkerSearchEngineTest)
./gradlew testDebugUnitTest

# Compilar APK Release (com R8 / shrinkResources)
./gradlew assembleRelease

# Instalar no dispositivo conectado via ADB
adb install -r app/build/outputs/apk/release/app-release.apk
```

---

## Aviso / Disclaimer

Este é um projeto pessoal e independente, escrito do zero em Kotlin e Jetpack Compose. **OmaLauncher** não é afiliado, associado, mantido ou endossado pelo **Niagara Launcher** nem pelo projeto **Omarchy**. Referências de ergonomia e compatibilidade de paletas (`colors.toml`) existem apenas para descrever a inspiração visual/funcional e a interoperabilidade de temas.

---

## Licença

Projeto pessoal desenvolvido para uso próprio e experimentação com Jetpack Compose e temas estilo Omarchy no Android.
