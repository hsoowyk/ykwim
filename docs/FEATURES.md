# ykwim — tudo que o app tem

O app é em inglês: os nomes entre aspas são os que aparecem na tela.
Vale para os dois APKs (`ykwim-sem-patch.apk` e `ykwim-com-patch.apk`), menos a seção 16, que é
só do APK com o patch. Nada disso foi testado num celular de verdade ainda.

## 1. Primeira abertura e plugins (de onde vem a música)

- **O app não vem com música nenhuma dentro.** Na primeira vez ele pergunta "Where should your
  music come from?":
  - "Use this repository": usa o repo padrão do ykwim no GitHub.
  - "I have a repository": usa o teu repo (link de `index.json` ou de repo do GitHub).
  - "Skip for now": pula.
- **Escolher plugins:** ele lê o repo e mostra a lista com os recomendados já marcados (YouTube
  Music e Letras). Depois instala um por um.
- **Sem plugin de fonte:** a Home mostra "No music source yet" com o botão "Set up plugins".
- **Repo padrão (8 plugins):**
  - **YouTube Music:** busca, home, rádio, artista, álbum, stream e login. Usa o NewPipe
    Extractor e vários clientes do YouTube (Android VR, NewPipe, iOS, YT Music, TV) e troca de
    cliente sozinho se um quebrar.
  - **Letras:** Better Lyrics, Kugou, NetEase e LRCLIB, com sincronia por palavra.
  - **Links do Spotify:** abre playlist, álbum ou música e toca pelo YouTube.
  - **Last.fm:** scrobble com a tua chave de API.
  - **Deezer**, **rádios da internet**, **ListenBrainz** e **Subsonic/Navidrome**.
- **Tela Plugins** (Settings → Plugins):
  - Instalar de arquivo (`.yk`, `.zip`, `plugin.json`, `.js`), de link ou de catálogo.
  - Adicionar e remover repos ("Add a repository", "Add ykwim's default repository").
  - Ligar, desligar e desinstalar.
  - Ordem geral, e ordem por função ("Priority": quem responde primeiro na busca, nas letras
    etc).
- **Página de cada plugin:**
  - O que ele faz ("Can do").
  - Configurações próprias. Senhas e cookies ficam criptografados no celular.
  - Log de chamadas e o último erro.
- **Pacotes de ícones (xtm) e animações de troca de tela (ani)**, vindos de plugins.
- **Updates de plugins:** checa 2x por dia, tem "Check now" e "Update all". Com "Update by
  themselves" ligado, instala sozinho quando nada tá tocando.
- **Formato próprio `NOME.yk.TIPO`:** abrir um arquivo `.yk` no celular instala o plugin.
- **Tipos de plugin:** `src` (fonte), `fnt` (stream, letras, capa), `evt` (eventos), `dep`
  (dependência), `ani` (animação), `xtm` (mudanças extremas).
- **Jeitos de rodar:** declarativo (só JSON), script (JavaScript) ou nativo (dex, código
  Android).

## 2. Home

- Saudação por horário com teu nome ("Good morning, …").
- **Seções:**
  - "Just like you": quick picks.
  - "One more time": ouvir de novo.
  - "⏳ Time capsule": o que tu ouvia nessa época, semanas ou meses atrás.
  - "On repeat": o que tu mais toca.
  - "You used to love these": favoritas esquecidas.
  - "Stylish like you": artistas.
  - "Refine your taste": prateleiras do plugin.
  - "Get cultured": paradas e charts.
- "Surprise me": mix aleatório das tuas músicas.
- Dá pra esconder seções em Settings → Layout → "Home shelves".

## 3. Busca

- Filtros: All, Songs, Videos, Albums, Artists, Playlists, com carregamento infinito.
- Sugestões enquanto digita e "Recent" com o histórico de buscas.
- **"By a lyric line":** acha a música por um pedaço da letra.
- Colar um link do YouTube ou do YT Music abre direto.

## 4. Biblioteca

- **Do YouTube Music logado:** "Liked songs" e "Your playlists".
- **Do celular:**
  - "Favorites".
  - "Most played".
  - "Downloads".
  - "Cached": o que já tocou fica guardado no cache.
- **"Smart lists":**
  - Most played: só escutas de verdade, 30 s ou metade da música.
  - Best rated: as de 4 e 5 estrelas.
  - Forgotten favorites: curtidas e paradas há 30 dias.
  - Often skipped: mais puladas que terminadas.
  - Hidden songs.
  - Todas têm "Save as playlist".
- **Playlists locais:**
  - Criar, renomear, apagar e reordenar.
  - "Merge with…" junta com outra; "Remove repeats" tira duplicadas.
  - Exportar `.m3u8` ou `.mepw` (abre no meofishes); "Export all".
  - Importar de arquivo ou de link de playlist e álbum.
- **"Stats & receipts":** minutos, top músicas e artistas por Today, Week, Month ou All. "Share
  receipt" vira um cupom pra compartilhar. Tudo fica só no celular.

## 5. Player

- **Capa em disco** que gira como vinil. Liga e desliga, e dá pra mudar a velocidade. Ou capa
  quadrada, se preferir.
- **Fundo que pulsa** com grave e agudo ("Reactive gradient").
- **Barra de tempo em ondas:** toca pra pular ou arrasta pra procurar. Os tempos somem sozinhos
  depois de uns segundos.
- **Selo de qualidade:** HQ ou Lossless, com codec e bitrate.
- Botões: curtir, letra, anterior, play/pause, próxima e ⋮ (mais).
- **Mini player:**
  - Mostra a linha da letra cantando agora.
  - Alça `=`: arrasta pra baixo diminui, pra cima aumenta, bem pra cima abre o player.

## 6. Menu "mais" do player (⋮)

- **"Mood"**, de "Comfort" a "Adventure": o rádio puxa mais das tuas conhecidas ou mais
  novidades.
- **Modo de tocar:** shuffle; repetir tudo, uma, ou repetir N vezes ("Repeat ×N").
- Velocidade, e "Pitch follows speed" (o tom acompanha a velocidade, tipo vinil).
- Modo de som e som ambiente (detalhes na seção 9).
- **"Sleep timer":** em minutos ou "End of song", com fade no final.
- **"Alarm":** acorda tocando tua fila ou um mix, com o volume subindo em 1 minuto.
- **"Loop a part":** marca início e fim e aquele trecho repete.
- **"Listen together":** detalhes na seção 11.
- Baixar, compartilhar e abrir a fila.

## 7. Menu da música (⋮ ou segurar)

- Tocar a seguir ("Play next"), "Add to queue", "Start radio", adicionar a playlist (ou criar
  uma).
- Favoritar, baixar, "Go to artist", "Share" e "Copy link".
- "Suggest to room": sugerir pra sala do Listen Together.
- **Só pra essa música:**
  - "Remember speed & pitch": lembra velocidade e tom.
  - "Always start from here": sempre começa daquele ponto.
  - Nota de 1 a 5 estrelas.
- **Menos disso:**
  - "Hide this song": nunca mais toca em rádio, shuffle ou mix.
  - "Block <artista>": tira o artista do rádio.

## 8. Fila e rádio

- Segura pra reordenar, com shuffle e repeat. Mostra o tempo que falta.
- **"✦ por quê":** explica por que o rádio escolheu cada música.
- Autoplay de rádio quando a fila acaba ("Autoplay radio").
- O rádio tira reuploads da mesma música e prefere música a vídeo.
- **"Smart shuffle":** o mesmo artista não toca duas vezes seguidas.
- **"Skip-aware radio":** pula as escondidas, os bloqueados e as que tu sempre pula.
- **"Remember the queue":** volta de onde parou depois de fechar o app.
- **"Private session":** não salva histórico nem estatística.
- A próxima música é preparada antes de chegar a vez dela.

## 9. Áudio

- **Volume:**
  - "Normalize volume": todas no mesmo volume.
  - "Skip silence": corta silêncio.
  - "Fade between songs": crossfade.
  - "Fade on play and pause": play e pause suaves.
- **Modos de som:** Normal, Nightcore, Slowed + reverb, 8D, Karaoke.
- **Efeitos:** pré-amp, reverb, "Headphone crossfeed", mono, balanço esquerdo/direito.
- **Som ambiente por cima da música:** chuva, vento, ondas, ruído branco, ruído marrom, com
  volume próprio.
- **Equalizador:** bandas e presets do aparelho, "Flat", e reforço de grave ("Bass boost").
- **Velocidade e tom** separados, com "Reset".
- **SponsorBlock:** pula falas, intros, patrocínio e "se inscreva" em clipes (base da
  comunidade em sponsor.ajay.app).

## 10. Letras

- Sincronizada por linha ou por palavra. Toca numa linha pra pular pra ela.
- **Visual:**
  - Tamanho do texto.
  - "Stretch the sung syllable": a palavra estica enquanto é cantada.
  - "Breathing dots": três pontinhos em partes instrumentais.
  - Alinhamento à esquerda ou no centro.
- **Ajuste de sincronia:** −0,5 s / +0,5 s.
- **Romanização** de japonês, coreano e cirílico: embaixo da linha ou no lugar dela.
- **Tradução** linha por linha (botão 文A), escolhendo o idioma.
- Ordem das fontes em Settings → Lyrics → "Sources".
- **Ações:**
  - "Search again": busca de novo.
  - "Share as a card": gera uma imagem com a linha.
  - "Share lyric" nas smart lists.

## 11. Social

- **Listen Together:**
  - Cria uma sala ou entra por código ou link.
  - O dono aprova quem entra, pode expulsar, passar o controle e aceitar sugestões.
  - Compatível com salas do Metrolist, SimpMusic e meofishes.
  - Só passa a música, o tempo e teu nome.
- **Discord:**
  - Login, e "Listening to YouTube Music" no teu perfil ("Rich presence").
  - O Discord não permite isso oficialmente, então é por tua conta e risco.

## 12. Conta, downloads e backup

- **Login pelo plugin (YouTube Music):** curtidas sincronizam, aparecem tuas playlists e a home
  fica personalizada. "Sign out" esquece a conta.
- **Downloads:**
  - Por música ou álbum inteiro ("Download all").
  - Ficam pra sempre e tocam offline.
- **Cache automático** de tudo que toca, com tamanho máximo e "Clear cache".
- **Backup:**
  - "Back up" salva configurações, favoritos, histórico, playlists e estatísticas num arquivo.
    "Restore" carrega de volta.
  - **"Import from Metrolist":** traz curtidas, histórico, contagem de plays, playlists e buscas
    do Metrolist, InnerTune ou OuterTune.
- "Clear listening history" apaga o histórico.

## 13. Fora do app

- **Notificação:** controles de mídia e botão de coração.
- **Widget na tela inicial:** capa, título, anterior, play/pause e próxima.
- **Android Auto:**
  - Navega por Liked, Recent, On repeat, Picks e Playlists.
  - Tem busca, e pedido por voz tipo "tocar X".
- **Links que o app abre:**
  - YouTube e YT Music.
  - Spotify, pelo plugin.
  - Convite do Listen Together.
  - Arquivos `.yk`.

## 14. Aparência

- **Temas:**
  - System, Dark ou Light.
  - "Material You": cores do papel de parede (Android 12+).
  - "AMOLED black", que funciona junto com o Material You.
  - 7 paletas: ykwim, Fishalike, Abyss, Sakura Paper, Ink, Moss, Daylight.
  - 6 cores de destaque: vermelho pastel, pêssego, lilás, céu, menta, manteiga.
- **Layout:**
  - Tela inicial: Home, Library ou Search ("Start on").
  - Capas quadradas ("Square covers").
  - "Interface size" de 75 a 120%.
  - Esconder seções da Home.
- **Sensação:** vibração em cada toque ("Haptics") e sonzinhos de interface ("UI sounds").

## 15. Diagnóstico

- **"Logs":** o que carregou, o que travou, que música falhou. Tem filtro e "Share logs".
- **"Crash reports"** e um aviso "ykwim crashed last time" com botão pra ver o motivo.
- **"Local brain":** quantas músicas o app conhece, quantos plays registrou e quantas playlists
  tem.

## 16. Só no `ykwim-com-patch.apk`

- **Login por script:**
  - Um plugin pode ter o próprio botão de login na página dele.
  - O JavaScript da página devolve um token com `ykwim.done(...)`.
- **API de plugins 2.**
- Plugin de script reinicia quando tu muda as configurações dele.

## Ainda não tem

- Explorar por mood e gênero, e lançamentos.
- Arrastar o mini player pro lado pra pular música.
- Salvar fila ou álbum como playlist com um toque.
- Economia de dados no 4G.
- Download automático das curtidas.
- Cast pra TV, podcasts, reconhecer música tipo Shazam.
- Componentes do Material 3: só as cores são Material You.
- Plugins xtm extremos.
