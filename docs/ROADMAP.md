# ykwim — tudo que o app tem

O app é em inglês: os nomes entre aspas são os que aparecem na tela.
Vale para os dois APKs (`ykwim-sem-patch.apk` e `ykwim-com-patch.apk`), menos a seção 16, que é
só do APK com o patch. Nada disso foi testado num celular de verdade ainda.

**O que é novo nesta versão:** tudo que tem 🆕 veio de outros apps de música (de celular, PC e
iOS: Metrolist, SimpMusic, Namida, Echo, Spotube, Kreate, Symfonium, Poweramp, Musicolet,
Plexamp, Roon, MusicBee, foobar2000, Cider, Marvis, Spotify, Apple Music, YouTube Music, Deezer,
Tidal) e **ainda não existe no código**. O que não tem 🆕 é o que o app já tinha. No fim tem uma
tabela com todas as fontes e APIs.

## 1. Primeira abertura e plugins (de onde vem a música)

- **O app não vem com música nenhuma dentro.** Na primeira vez ele pergunta "Where should your
  music come from?":
  - "Use this repository": usa o repo padrão do ykwim no GitHub.
  - "I have a repository": usa o teu repo (link de `index.json` ou de repo do GitHub).
  - "Skip for now": pula.
- 🆕 **Tour rápido** antes: 3 telas mostrando o player, a letra e o Listen Together, com "Skip".
- 🆕 **"Coming from another app?"** já na primeira tela: abre o import do Metrolist e dos outros
  (seção 12).
- 🆕 **"Pick a few artists you like":** escolhe uns artistas pra Home não começar vazia.
- 🆕 **Idioma e região do conteúdo** (charts, letras, tradução), separado do idioma do app.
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
- 🆕 **Repo padrão, plugins novos** (vêm desmarcados, tu escolhe):
  - **Fontes de música:** SoundCloud, Bandcamp, Audius, Jamendo, Internet Archive (com o Live
    Music Archive, shows gravados), JioSaavn, e um reserva do YouTube por Piped e Invidious pra
    quando o NewPipe quebrar.
  - **Serviços pagos (com a tua assinatura):** Apple Music, Tidal, Qobuz e Spotify.
  - **Servidores próprios:** Jellyfin, Plex, Emby, Ampache, Funkwhale, Kodi e Audiobookshelf. O
    Subsonic já cobre Navidrome, Gonic, Airsonic, LMS e OpenSubsonic.
  - **Rede e nuvem:** SMB (pasta compartilhada do PC), WebDAV, FTP/SFTP, Nextcloud, Google
    Drive, Dropbox, OneDrive, pCloud e Box.
  - **Arquivos do celular:** as músicas que já estão no aparelho (seção 21).
  - **Podcasts:** Podcast Index, busca de podcasts do iTunes e qualquer RSS.
  - **Rádios:** Radio Browser (mais de 50 mil rádios abertas, por país, gênero e idioma).
  - **Letras extras:** LyricsPlus (palavra e sílaba), Musixmatch (com tua conta), Genius (letra e
    explicação), QQ Music, letras do Spotify e do Apple Music (com login) e legenda/transcrição
    do YouTube.
  - **Metadados e capas:** MusicBrainz, Cover Art Archive, Discogs, TheAudioDB, Fanart.tv,
    Wikipedia/Wikidata e AcoustID (reconhece arquivo pelo som).
  - **Scrobble e stats:** Libre.fm, Maloja e importação do stats.fm.
  - **Comunidade do YouTube:** Return YouTube Dislike e DeArrow (títulos e capas sem
    caça-clique).
  - **Links:** Odesli/song.link: abre link de qualquer serviço achando a mesma música na tua
    fonte.
  - **Shows:** Bandsintown e Songkick (seção 17).
  - **Reconhecer música:** Shazam, AudD e ACRCloud (seção 22).
  - **Cast:** Google Cast, DLNA/UPnP, Sonos, AirPlay, F-Cast, Kodi e Snapcast (seção 20).
  - **IA (com tua chave ou local):** OpenAI, Gemini, OpenRouter, Groq, Mistral, Ollama e LM
    Studio (seção 23).
  - **Tradução:** Google Tradutor, DeepL (chave), LibreTranslate (servidor próprio) e tradução
    no aparelho, sem internet.
- **Tela Plugins** (Settings → Plugins):
  - Instalar de arquivo (`.yk`, `.zip`, `plugin.json`, `.js`), de link ou de catálogo.
  - Adicionar e remover repos ("Add a repository", "Add ykwim's default repository").
  - Ligar, desligar e desinstalar.
  - Ordem geral, e ordem por função ("Priority": quem responde primeiro na busca, nas letras
    etc).
  - 🆕 Filtro por "Can do" com selos (busca, letras, stream, login, cast…) e busca na lista.
  - 🆕 **"Health check":** testa todos os plugins com uma busca de exemplo e mostra quem tá
    funcionando (verde), lento (amarelo) ou quebrado (vermelho).
  - 🆕 Selo de repo verificado, e aviso quando um plugin pede permissão nova num update.
- **Página de cada plugin:**
  - O que ele faz ("Can do").
  - Configurações próprias. Senhas e cookies ficam criptografados no celular.
  - Log de chamadas e o último erro.
  - 🆕 "Permissions": o que ele pode usar (internet, tua biblioteca, notificações, microfone,
    localização), com chave pra negar cada uma.
  - 🆕 Quanto de dado e de bateria ele gastou na semana.
  - 🆕 "Proxy" só pra esse plugin (pra serviço que não funciona no Brasil).
  - 🆕 "Changelog" de cada versão e "Roll back" pra voltar pra anterior.
  - 🆕 "Clear plugin data": apaga só os dados dele.
- **Pacotes de ícones (xtm) e animações de troca de tela (ani)**, vindos de plugins.
- **Updates de plugins:** checa 2x por dia, tem "Check now" e "Update all". Com "Update by
  themselves" ligado, instala sozinho quando nada tá tocando.
  - 🆕 "Only on Wi-Fi".
- **Formato próprio `NOME.yk.TIPO`:** abrir um arquivo `.yk` no celular instala o plugin.
- **Tipos de plugin:** `src` (fonte), `fnt` (stream, letras, capa), `evt` (eventos), `dep`
  (dependência), `ani` (animação), `xtm` (mudanças extremas).
  - 🆕 Tipos novos: `thm` (tema: paleta, fonte, formas), `vis` (visualizador), `dsp` (efeito de
    áudio, só nativo), `out` (cast e outros aparelhos), `brn` (IA, o "cérebro") e `pod`
    (podcasts e audiolivros).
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
- 🆕 **Seções novas:**
  - "Right now": playlist que muda com a hora e o dia da semana ("segunda de manhã, foco"),
    com nome e capa próprios.
  - "Your mixes": até 6 mixes por gênero ou vibe, renovados todo dia.
  - "Weekly dig": descobertas da semana, com chips de gênero pra puxar pra um lado.
  - "Fresh drops": lançamentos dos artistas que tu segue ou mais ouve.
  - "Coming soon": álbuns que vão sair, com contagem regressiva e aviso no dia.
  - "Born today": discos que fazem aniversário de lançamento hoje.
  - "Back in time": o que tu ouvia nesse mesmo dia, 1, 2 ou 5 anos atrás.
  - "Pick of the day": um álbum ou playlist da tua biblioteca sorteado por dia.
  - "Live near you": shows perto de ti (só se tu ligar a localização).
  - "New episodes": dos podcasts que tu assina.
- "Surprise me": mix aleatório das tuas músicas.
- 🆕 **"Pinned":** fixa até 8 artistas, álbuns ou playlists no topo.
- 🆕 **"Speed dial":** grade 3×3 com o que tu mais toca; um toque e já toca.
- 🆕 **Chips no topo:** "All", "Music", "Podcasts", "Videos", "Relax", "Energize", "Focus",
  "Workout", "Party", "Sleep".
- Dá pra esconder seções em Settings → Layout → "Home shelves".
- 🆕 Arrastar pra reordenar as seções, e "Add a shelf" pra criar uma seção tua com regras (tipo
  "rock que eu não ouço há 2 meses").
- 🆕 Puxar pra baixo atualiza tudo; "Refresh" em cada seção troca só ela.
- 🆕 Com IA ligada, a barra "What do you want to hear?" no topo (seção 23).

## 3. Busca

- Filtros: All, Songs, Videos, Albums, Artists, Playlists, com carregamento infinito.
  - 🆕 Filtros novos: Podcasts, Episodes, Lyrics, "In my library" e "Downloaded".
- Sugestões enquanto digita e "Recent" com o histórico de buscas.
  - 🆕 Segura pra apagar uma busca do "Recent"; "Clear all".
- **"By a lyric line":** acha a música por um pedaço da letra.
  - 🆕 O resultado mostra a linha que bateu, destacada.
- Colar um link do YouTube ou do YT Music abre direto.
  - 🆕 Também Spotify, Apple Music, Deezer, Tidal, SoundCloud, Bandcamp, Amazon Music e
    song.link: abre a mesma música pela tua fonte.
- 🆕 **"Everywhere":** busca em todas as fontes ao mesmo tempo, com aba por plugin, e junta a
  mesma música vinda de lugares diferentes.
- 🆕 **Tolera erro de digitação** ("beyonse" acha Beyoncé).
- 🆕 **Busca avançada:** `artist:`, `album:`, `year:2010..2015`, `bpm:120..130`, `key:Am`,
  `rating:>=4`, `plays:>20`, `lang:pt` e `-ao vivo` pra excluir.
- 🆕 **Voz:** microfone na barra. **"Hum to search":** cantarola ou assovia e ele acha (seção
  22).
- 🆕 **Do jeito que tu fala:** "músicas tristes dos anos 2000 em português" (com IA, seção 23).
- 🆕 **"Browse"** quando a caixa tá vazia: gêneros, moods, décadas e países (seção 17).

## 4. Biblioteca

- **Do YouTube Music logado:** "Liked songs" e "Your playlists".
- **Do celular:**
  - "Favorites".
  - "Most played".
  - "Downloads".
  - "Cached": o que já tocou fica guardado no cache.
- 🆕 **Visões:** Songs, Albums, Artists, "Album artists", Genres, Composers, Years, Decades,
  Folders, Languages, Moods e Tags, em lista ou grade, com ordenação por nome, data, plays,
  duração, "Date added" ou nota.
- 🆕 **"Following":** artistas que tu segue, com aviso de lançamento. E "Saved albums" e
  "Saved podcasts".
- 🆕 **"Smart filters":** chips em cima das curtidas pra filtrar por gênero, mood ou atividade,
  com "Save as playlist".
- **"Smart lists":**
  - Most played: só escutas de verdade, 30 s ou metade da música.
  - Best rated: as de 4 e 5 estrelas.
  - Forgotten favorites: curtidas e paradas há 30 dias.
  - Often skipped: mais puladas que terminadas.
  - Hidden songs.
  - Todas têm "Save as playlist".
- 🆕 **"New smart list":** tu monta as regras.
  - Campo (artista, gênero, ano, plays, nota, BPM, tom, "Date added", última vez tocada, fonte,
    idioma, duração…), operador e valor.
  - "All of these" ou "Any of these", limite (50 músicas, 3 horas), ordem, e "Live update" ou
    fixa.
  - As mesmas regras funcionam na busca.
- **Playlists locais:**
  - Criar, renomear, apagar e reordenar.
  - "Merge with…" junta com outra; "Remove repeats" tira duplicadas.
  - Exportar `.m3u8` ou `.mepw` (abre no meofishes); "Export all".
  - Importar de arquivo ou de link de playlist e álbum.
  - 🆕 Pastas de playlists.
  - 🆕 Capa tua (foto, colagem das 4 capas ou gerada), descrição e cor.
  - 🆕 "Sync with source": a playlist local espelha uma do YouTube Music (ou de outro plugin)
    nos dois sentidos.
  - 🆕 "Find duplicates" na biblioteca toda.
  - 🆕 Ordenar por qualquer campo e "Shuffle order" (embaralha a ordem salva de vez).
  - 🆕 "Recently deleted": playlist apagada fica 30 dias pra voltar.
  - 🆕 Importar CSV e links do Spotify, Apple Music, Deezer, Tidal e SoundCloud (cada um pelo
    seu plugin).
  - 🆕 Playlist colaborativa: manda o link e os amigos adicionam (pela sala do Listen Together).
- **"Stats & receipts":** minutos, top músicas e artistas por Today, Week, Month ou All. "Share
  receipt" vira um cupom pra compartilhar. Tudo fica só no celular.
  - 🆕 "Listening clock": em que hora do dia tu mais ouve.
  - 🆕 Gêneros, décadas e idiomas que tu mais ouve, e as descobertas novas do período.
  - 🆕 "Streak": quantos dias seguidos tu ouviu música.
  - 🆕 "Your month" e "Your year": retrospectiva em stories (tela cheia, toca pra passar) que
    vira imagem pra compartilhar.
  - 🆕 "All time": tudo desde o primeiro play, até de antes do app, se tu importar (seção 12).
  - 🆕 Comparar dois períodos ("esse mês vs. mês passado").
  - 🆕 Exportar em CSV ou JSON.
- 🆕 **"Bookmarks":** pontos marcados dentro de músicas e episódios (seção 7).

## 5. Player

- **Capa em disco** que gira como vinil. Liga e desliga, e dá pra mudar a velocidade. Ou capa
  quadrada, se preferir.
- 🆕 **Mais estilos ("Player style"):** "Full bleed" (capa na tela toda, texto por cima),
  "Canvas" (vídeo curto em loop atrás, quando a fonte tem), "Minimal" (só título, tempo e
  botões) e "Cassette" (fita girando, por diversão).
- **Fundo que pulsa** com grave e agudo ("Reactive gradient").
  - 🆕 Ou capa borrada, capa animada (quando a fonte tem), partículas que pulam com o grave, ou
    o visualizador.
- 🆕 **Visualizador:** barras de espectro, onda, círculo, e presets do MilkDrop (`.milk`, pelo
  projectM). Dois toques pra tela cheia.
- **Barra de tempo em ondas:** toca pra pular ou arrasta pra procurar. Os tempos somem sozinhos
  depois de uns segundos.
- **Selo de qualidade:** HQ ou Lossless, com codec e bitrate.
  - 🆕 **"Sound path":** tocar no selo mostra o caminho do som: fonte → arquivo (codec,
    bitrate, sample rate, bits) → efeitos ligados (EQ, normalização, velocidade) → saída
    (alto-falante, fone com fio, Bluetooth com LDAC/aptX/AAC/SBC, cast). A cor diz se chegou sem
    perda (roxo), em alta (verde), alterado por efeito (azul) ou em baixa (amarelo).
- Botões: curtir, letra, anterior, play/pause, próxima e ⋮ (mais).
  - 🆕 "Customize controls": escolhe quais botões aparecem (shuffle, repetir, sleep timer,
    velocidade, cast, letra, fila, Co-DJ) e em que ordem.
- 🆕 **Gestos:** arrasta a capa pro lado pra trocar de música; dois toques na capa abrem a
  letra; segurar faz uma ação que tu escolhe; arrastar pra baixo minimiza.
- 🆕 **Informações:** BPM, tom e escala ("Key: A minor"), ano, gravadora, quantas vezes tu
  ouviu, e créditos (compositores, produtores, músicos).
- 🆕 **Paisagem e tablet:** capa de um lado, letra ou fila do outro.
- 🆕 **Em vídeo do YouTube:** curtidas e não curtidas, e o mapa de "mais repetido" na barra.
- **Mini player:**
  - Mostra a linha da letra cantando agora.
  - Alça `=`: arrasta pra baixo diminui, pra cima aumenta, bem pra cima abre o player.
  - 🆕 Arrastar pro lado troca de música.
  - 🆕 "Party mode": as bordas respiram com a batida.
  - 🆕 Barra de progresso fininha embaixo.

## 6. Menu "mais" do player (⋮)

- **"Mood"**, de "Comfort" a "Adventure": o rádio puxa mais das tuas conhecidas ou mais
  novidades.
- **Modo de tocar:** shuffle; repetir tudo, uma, ou repetir N vezes ("Repeat ×N").
- Velocidade, e "Pitch follows speed" (o tom acompanha a velocidade, tipo vinil).
- Modo de som e som ambiente (detalhes na seção 9).
- **"Sleep timer":** em minutos ou "End of song", com fade no final.
  - 🆕 E "After N songs", "End of album", "End of chapter" e "Shake to add 5 min".
- 🆕 **"Bedtime":** avisa a hora de dormir e liga o sleep timer sozinho.
- **"Alarm":** acorda tocando tua fila ou um mix, com o volume subindo em 1 minuto.
- **"Loop a part":** marca início e fim e aquele trecho repete.
- **"Listen together":** detalhes na seção 11.
- 🆕 **"Co-DJ":** coloca músicas parecidas no meio do teu álbum ou playlist, sem tirar nada.
  - "One extra" (uma a cada duas), "Same artist twice" (duas seguidas do mesmo artista), "Deep
    cuts" (lados B e faixas pouco tocadas), "Wander" (vai se afastando do gênero e volta).
  - "Hold this vibe": trava o rádio no clima de agora.
- 🆕 **"Host":** uma voz fala entre as músicas (nome, artista, uma curiosidade, a hora) com IA e
  a voz do celular. Tu escolhe a cada quantas músicas.
- 🆕 **"Output":** escolhe onde o ykwim toca (alto-falante, fone, Bluetooth, cast) sem mexer no
  som dos outros apps.
- 🆕 **"Pause rules":** pausa em ligação, abaixa em notificação, pausa quando tira o fone ou o
  volume vai a zero, e volta a tocar quando conecta o fone (tu escolhe por aparelho).
- 🆕 "Bookmark this moment": guarda o ponto exato pra voltar depois.
- 🆕 "Song info": créditos, BPM e tom, sobre a música e de onde veio o arquivo.
- 🆕 Atalhos pra "Visualizer", "Equalizer" e "Cast".
- 🆕 "Set as ringtone" e "Set as alarm sound" (só das baixadas).
- Baixar, compartilhar e abrir a fila.

## 7. Menu da música (⋮ ou segurar)

- Tocar a seguir ("Play next"), "Add to queue", "Start radio", adicionar a playlist (ou criar
  uma).
  - 🆕 "Play after this album", "Add to queue…" (escolhe uma das filas, seção 8) e "Insert in
    order": várias músicas adicionadas entram em sequência, não invertidas.
  - 🆕 "Song radio" e "Artist radio" separados, e "Similar songs".
- Favoritar, baixar, "Go to artist", "Share" e "Copy link".
  - 🆕 "Go to album", "Credits", "About this song" (Genius e Wikipedia) e "Samples & covers"
    (de onde veio o sample e quem regravou).
  - 🆕 "Share" ganha imagem com capa, QR code e "Share as story" (vertical, com capa animada).
  - 🆕 "Open in…": abre a mesma música em outro serviço.
- 🆕 "Watch video": troca pro clipe no mesmo ponto.
- 🆕 **"Swap version":** outra versão da mesma música (ao vivo, remaster, acústica, explícita
  ou limpa, sped up).
- 🆕 **"Wrong song?":** a fonte pegou o vídeo errado; tu escolhe outro e o app lembra.
- "Suggest to room": sugerir pra sala do Listen Together.
- **Só pra essa música:**
  - "Remember speed & pitch": lembra velocidade e tom.
  - "Always start from here": sempre começa daquele ponto.
  - Nota de 1 a 5 estrelas.
  - 🆕 "Always end here" (corta o final), "Skip intro", "Bookmarks" e quantas vezes tocou.
- **Menos disso:**
  - "Hide this song": nunca mais toca em rádio, shuffle ou mix.
  - "Block <artista>": tira o artista do rádio.
  - 🆕 "Snooze for 30 days": some de rádio e mix por um mês, depois volta.
  - 🆕 "Don't count for my taste": não entra nas recomendações (pra quando tu tocou pra outra
    pessoa).
- 🆕 **Arquivos locais:** "Edit tags", "Edit lyrics", "Sync lyrics yourself" e "Show in folder".
- 🆕 "Download in…": escolhe a qualidade só desse download.

## 8. Fila e rádio

- Segura pra reordenar, com shuffle e repeat. Mostra o tempo que falta.
  - 🆕 Seleção múltipla, "Move to top" e "Remove played".
- 🆕 **Várias filas ("Queues"):** até 20; cada uma lembra a posição, o shuffle e o repeat.
  Tocar um álbum novo cria uma fila nova sem perder a anterior.
- 🆕 **"Save queue as playlist"** com um toque, e "Undo" depois de limpar a fila.
- 🆕 **"Queue history":** o que já tocou nessa sessão, pra voltar.
- **"✦ por quê":** explica por que o rádio escolheu cada música.
- Autoplay de rádio quando a fila acaba ("Autoplay radio").
- O rádio tira reuploads da mesma música e prefere música a vídeo.
- **"Smart shuffle":** o mesmo artista não toca duas vezes seguidas.
- 🆕 **Shuffle novo:**
  - "Fewer repeats": não fica repetindo as mesmas em playlist grande.
  - "Shuffle albums": embaralha os álbuns e toca cada um em ordem.
  - "Favor favorites": curtidas e bem avaliadas aparecem mais.
- **"Skip-aware radio":** pula as escondidas, os bloqueados e as que tu sempre pula.
- 🆕 **Rádios novos:**
  - "Library radio": só da tua biblioteca, pesando as que tu mais ouve.
  - "Deep cuts radio": só faixas menos conhecidas dos artistas que tu gosta.
  - "Decade radio": anos 70, 80, 90, 2000…
  - "From A to B": escolhe duas músicas e ele monta uma viagem de uma até a outra, mudando aos
    poucos.
- 🆕 **"Content filters":** esconder música feita por IA, só versão limpa ou só explícita, sem
  covers, sem remixes, sem ao vivo, só certos idiomas.
- **"Remember the queue":** volta de onde parou depois de fechar o app.
- **"Private session":** não salva histórico nem estatística.
- A próxima música é preparada antes de chegar a vez dela.

## 9. Áudio

- **Volume:**
  - "Normalize volume": todas no mesmo volume.
  - "Skip silence": corta silêncio.
  - "Fade between songs": crossfade.
  - "Fade on play and pause": play e pause suaves.
  - 🆕 "ReplayGain" (por faixa ou por álbum) quando o arquivo tem a tag.
  - 🆕 Alvo da normalização (−14, −16 ou −18 LUFS), "Limiter" e "Compressor".
  - 🆕 "Protect my ears": avisa e limita quando o fone fica alto demais por muito tempo.
- 🆕 **Transições:**
  - "Gapless" de verdade, e "Album-aware": não faz crossfade dentro de álbum ao vivo.
  - "Smart fade": o fade começa onde a música acaba de verdade, não num tempo fixo.
  - "DJ transitions": casa BPM e batida entre as músicas.
  - "Custom transition": numa playlist, escolhe a transição entre duas músicas (duração, curva
    de volume, EQ, efeito).
- **Modos de som:** Normal, Nightcore, Slowed + reverb, 8D, Karaoke.
- **Efeitos:** pré-amp, reverb, "Headphone crossfeed", mono, balanço esquerdo/direito.
  - 🆕 "Delay" (eco), "Stereo widen", "Virtualizer" (espacial no fone) e "Loudness" (realça
    grave e agudo no volume baixo).
- 🆕 **"Stems" (experimental):** separa voz, bateria, baixo e o resto no próprio celular, e tu
  abaixa ou tira cada um.
- **Som ambiente por cima da música:** chuva, vento, ondas, ruído branco, ruído marrom, com
  volume próprio.
- **Equalizador:** bandas e presets do aparelho, "Flat", e reforço de grave ("Bass boost").
  - 🆕 Equalizador próprio de 5 a 32 bandas ou paramétrico (frequência, ganho e Q por banda),
    com "Bass" e "Treble".
  - 🆕 "AutoEq": perfil pronto pro teu fone (milhares de modelos), sugerido quando conecta.
  - 🆕 Preset por saída: um pro fone, outro pro carro, outro pro alto-falante; troca sozinho.
  - 🆕 Importar e exportar presets.
- **Velocidade e tom** separados, com "Reset".
  - 🆕 Tom em semitons (±12).
- 🆕 **Qualidade:**
  - Uma qualidade no Wi-Fi e outra nos dados, e "Data saver".
  - Codec preferido (Opus ou AAC) e "Lossless when available".
  - Saída hi-res e bit-perfect por DAC USB, com reamostragem e dither.
  - Dolby Atmos e áudio espacial em binaural quando a fonte manda.
- **SponsorBlock:** pula falas, intros, patrocínio e "se inscreva" em clipes (base da
  comunidade em sponsor.ajay.app).
  - 🆕 Ação por categoria: pular, perguntar ou só marcar na barra.

## 10. Letras

- Sincronizada por linha ou por palavra. Toca numa linha pra pular pra ela.
  - 🆕 Sílaba por sílaba, vocais de fundo numa linha menor e duetos com cada cantor de um lado.
- **Visual:**
  - Tamanho do texto.
  - "Stretch the sung syllable": a palavra estica enquanto é cantada.
  - "Breathing dots": três pontinhos em partes instrumentais.
  - Alinhamento à esquerda ou no centro.
- **Ajuste de sincronia:** −0,5 s / +0,5 s.
- **Romanização** de japonês, coreano e cirílico: embaixo da linha ou no lugar dela.
  - 🆕 **"Pronunciation":** guia de como se canta, pra mais idiomas (chinês com pinyin, árabe,
    hebraico, hindi, tailandês, grego…).
- **Tradução** linha por linha (botão 文A), escolhendo o idioma.
  - 🆕 Motor da tradução: Google, DeepL, LibreTranslate, no aparelho (sem internet) ou IA com
    tua chave. A tradução fica guardada.
- Ordem das fontes em Settings → Lyrics → "Sources".
  - 🆕 Mostra de qual fonte veio, e "Prefer word-synced" troca de fonte se outra tiver por
    palavra.
- 🆕 **"Sing mode":** baixa a voz original num controle deslizante, luzes no ritmo e duas
  pessoas cantando em cores diferentes.
- 🆕 **Onde aparece:** "Fullscreen lyrics" em paisagem, na tela de bloqueio, por cima do clipe
  como legenda, e "Floating lyrics" (uma linha flutuando por cima de outros apps).
- 🆕 **Editor:** corrige a letra, e "Sync it yourself" (toca na tela a cada linha pra
  sincronizar); dá pra mandar pro LRCLIB.
- 🆕 Letra embutida nos arquivos locais e `.lrc`/`.ttml` do lado da música.
- 🆕 "Meaning": explicação de trechos (Genius), quando tiver.
- 🆕 Letras guardadas pra ver offline.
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
  - 🆕 Chat na sala e reações (emojis flutuando na tela de todo mundo).
  - 🆕 Fila em conjunto com voto pra pular.
  - 🆕 Entrar por QR code, e "Request to join" mandado pra um amigo.
  - 🆕 "Same Wi-Fi party": sala na rede local, sem internet nem servidor.
- 🆕 **"Friends":** o que os amigos estão ouvindo agora (só quem ligar), pelo servidor do
  Listen Together, pelo Last.fm ou pelo ListenBrainz.
- 🆕 **"Mix our tastes":** playlist que mistura o gosto de 2 a 10 pessoas e muda todo dia. Cada
  um manda um "taste card" (arquivo pequeno com o gosto, sem o histórico todo).
- 🆕 **"Quiz":** adivinhar a música por trechos da tua biblioteca, sozinho ou na sala.
- **Discord:**
  - Login, e "Listening to YouTube Music" no teu perfil ("Rich presence").
  - O Discord não permite isso oficialmente, então é por tua conta e risco.
  - 🆕 Capa, tempo e botão "Listen along" no perfil.
- 🆕 Status no Telegram e no Slack, por plugin.

## 12. Conta, downloads e backup

- **Login pelo plugin (YouTube Music):** curtidas sincronizam, aparecem tuas playlists e a home
  fica personalizada. "Sign out" esquece a conta.
  - 🆕 Várias contas e troca rápida.
- 🆕 **"Profiles":** mais de uma pessoa no mesmo celular, cada uma com histórico, curtidas,
  stats e recomendações próprias.
  - 🆕 "Kids profile": sem explícitas, sem configurações e com PIN pra sair.
- **Downloads:**
  - Por música ou álbum inteiro ("Download all").
  - Ficam pra sempre e tocam offline.
  - 🆕 Qualidade, "Only on Wi-Fi" e pasta (até no cartão SD).
  - 🆕 Capa, tags e letra dentro do arquivo, e nome por modelo (`{artist} - {title}`).
  - 🆕 "Auto-download liked": baixa tudo que tu curte.
  - 🆕 "Keep in sync": playlist marcada baixa as músicas novas sozinha.
  - 🆕 "Smart downloads": mantém até X GB com o que tu mais ouve, trocando sozinho.
  - 🆕 Fila de downloads com pausar, retomar e "Retry".
  - 🆕 Corta os trechos do SponsorBlock e divide vídeo longo por capítulo.
  - 🆕 "Upgrade quality": troca o arquivo quando aparece versão melhor.
- **Cache automático** de tudo que toca, com tamanho máximo e "Clear cache".
  - 🆕 "Pre-cache next": guarda as próximas N músicas (pra túnel e metrô).
  - 🆕 "Cache priority": o que nunca sai do cache.
- **Backup:**
  - "Back up" salva configurações, favoritos, histórico, playlists e estatísticas num arquivo.
    "Restore" carrega de volta.
  - **"Import from Metrolist":** traz curtidas, histórico, contagem de plays, playlists e buscas
    do Metrolist, InnerTune ou OuterTune.
  - 🆕 Backup automático diário ou semanal pra uma pasta, Google Drive, Nextcloud ou WebDAV, com
    senha.
  - 🆕 **"Import from…"** mais apps: SimpMusic, Kreate/RiMusic/ViMusic, Namida, Musicolet,
    Poweramp, histórico do Spotify (o pedido de dados), Last.fm, YouTube Takeout, stats.fm e CSV.
  - 🆕 "Sync devices": junta histórico e playlists entre teus aparelhos na mesma rede, sem
    nuvem.
  - 🆕 "Send login to another device" por QR code (do celular pro PC).
- "Clear listening history" apaga o histórico.
- 🆕 "Export everything": todos os teus dados num JSON.

## 13. Fora do app

- **Notificação:** controles de mídia e botão de coração.
  - 🆕 Botões que tu escolhe (curtir, shuffle, repetir, +10 s, fechar) e a linha da letra.
- **Widget na tela inicial:** capa, título, anterior, play/pause e próxima.
  - 🆕 Mais widgets: disco girando, só capa 2×2, playlists, letra e "Stats" (minutos de hoje e
    top da semana).
- 🆕 **"Quick settings":** bloco de play/pause e de sleep timer.
- 🆕 **Atalhos no ícone** (segurar): "Surprise me", "Search", "Liked songs", "What's playing?".
- 🆕 **"Live updates" do Android 16:** chip com a música na barra de status.
- **Android Auto:**
  - Navega por Liked, Recent, On repeat, Picks e Playlists.
  - Tem busca, e pedido por voz tipo "tocar X".
  - 🆕 "Mood", rádios e as filas; e versão pra Android Automotive (carro com Android de
    fábrica).
- 🆕 **Assistente:** "Ok Google, toca X no ykwim".
- 🆕 **Bluetooth:** toca sozinho quando conecta no carro (tu escolhe quais aparelhos), e manda
  capa e letra pro rádio do carro quando ele aceita.
- 🆕 **Compartilhar pro ykwim:** manda texto ou link de qualquer app e ele busca.
- 🆕 Picture-in-picture pro clipe.
- **Links que o app abre:**
  - YouTube e YT Music.
  - Spotify, pelo plugin.
  - Convite do Listen Together.
  - Arquivos `.yk`.
  - 🆕 Apple Music, Deezer, Tidal, SoundCloud, Bandcamp e song.link.
  - 🆕 `ykwim://` (abre uma tela, música, playlist ou plugin).

## 14. Aparência

- **Temas:**
  - System, Dark ou Light.
  - "Material You": cores do papel de parede (Android 12+).
  - "AMOLED black", que funciona junto com o Material You.
  - 7 paletas: ykwim, Fishalike, Abyss, Sakura Paper, Ink, Moss, Daylight.
  - 6 cores de destaque: vermelho pastel, pêssego, lilás, céu, menta, manteiga.
  - 🆕 "Cover colors": o app inteiro pega as cores da capa que tá tocando.
  - 🆕 "Frosted": vidro fosco com a capa atrás.
  - 🆕 Tema por horário: claro de dia, escuro de noite.
  - 🆕 "Theme editor": monta a paleta e salva como plugin `thm` pra compartilhar.
- 🆕 **Material 3 Expressive:** botões, sliders, formas e animações novas, não só as cores.
- 🆕 **Fontes:** 6 do app e qualquer `.ttf` tua.
- 🆕 **Ícone do app:** 8 opções, incluindo o que muda com o tema.
- 🆕 **Papel de parede** teu atrás das telas.
- **Layout:**
  - Tela inicial: Home, Library ou Search ("Start on").
  - Capas quadradas ("Square covers").
  - "Interface size" de 75 a 120%.
  - Esconder seções da Home.
  - 🆕 Barra de baixo: reordenar, tirar abas, só ícone ou ícone com nome.
  - 🆕 Colunas da grade separadas pra retrato e paisagem; densidade das listas.
- **Sensação:** vibração em cada toque ("Haptics") e sonzinhos de interface ("UI sounds").
  - 🆕 "Reduce motion": desliga disco girando, partículas e transições.

## 15. Diagnóstico

- **"Logs":** o que carregou, o que travou, que música falhou. Tem filtro e "Share logs".
- **"Crash reports"** e um aviso "ykwim crashed last time" com botão pra ver o motivo.
- **"Local brain":** quantas músicas o app conhece, quantos plays registrou e quantas playlists
  tem.
- 🆕 **"Health check"** dos plugins (seção 1) e **"Sound path"** (seção 5).
- 🆕 **"Plugin profiler":** quanto tempo cada plugin leva em cada chamada.
- 🆕 **"Network":** o que saiu do celular, pra onde e por qual plugin.
- 🆕 **"Database":** compacta, refaz o índice e acha arquivos que sumiram.
- 🆕 **"Diagnostic bundle":** logs e configurações num zip, sem senhas nem cookies.
- 🆕 **"Debug overlay":** FPS, memória e o que tá carregando.

## 16. Só no `ykwim-com-patch.apk`

- **Login por script:**
  - Um plugin pode ter o próprio botão de login na página dele.
  - O JavaScript da página devolve um token com `ykwim.done(...)`.
- **API de plugins 2.**
- Plugin de script reinicia quando tu muda as configurações dele.

## 17. 🆕 Descobrir

- **Aba "Explore":**
  - "Moods & genres": grade colorida (Chill, Focus, Workout, Sertanejo, Forró, Funk, Brega,
    Pagode, MPB, Rock, K-pop, Lo-fi…).
  - "Charts": top por país e do mundo, com quem subiu e quem caiu.
  - "New releases": álbuns e singles novos da semana.
  - "Music videos": clipes novos e em alta.
- **Página de artista:**
  - Bio (Wikipedia e Last.fm), foto grande e ouvintes do mês.
  - Discografia separada (álbuns, singles e EPs, aparições, compilações), com ordenação.
  - "Essentials", "Heyday" (a melhor fase dele), "Artist radio" e "Shuffle".
  - "Similar artists" e "Map": mapa de bolhas ligando artistas parecidos, pra ir navegando.
  - "On tour": próximos shows.
- **"Rabbit hole":** da música vai pros créditos, do produtor pros outros discos dele, e assim
  vai.
- **"Live near you":** playlist dos artistas que vão tocar perto de ti nos próximos meses.

## 18. 🆕 Vídeo

- Troca entre áudio e clipe sem perder o ponto ("Song / Video").
- Até 1080p (4K quando tiver), legendas e idioma do áudio preferido.
- Gestos: volume e brilho arrastando nas laterais, dois toques pra pular 10 s, segurar pra 2×.
- Picture-in-picture, e tela cheia girando o celular.
- Capítulos e o mapa de "mais repetido".
- DeArrow: títulos e capas sem caça-clique.
- Clipe pros arquivos locais: acha pelo nome ou por um link do YouTube na tag.

## 19. 🆕 Podcasts e audiolivros

- Assinar por busca (Podcast Index, iTunes) ou colando um RSS.
- "New episodes" na Home, com download automático dos últimos N.
- Velocidade por podcast, "Smart speed" (tira as pausas sem mudar o ritmo) e "Voice boost".
- Lembra onde parou em cada episódio; "Mark as played".
- Capítulos, imagem de cada capítulo e transcrição quando o feed tem.
- Fila própria, separada da de música.
- Sync com gpodder.net e Nextcloud.
- **Audiolivros:** do Audiobookshelf ou arquivos `.m4b`/`.mp3`, com capítulos, marcadores e
  sleep timer "End of chapter".
- "Recap": resumo do que tu já ouviu do livro quando tu volta depois de um tempo (com IA,
  opcional).

## 20. 🆕 Tocar em outros aparelhos

- Chromecast/Google TV, DLNA/UPnP, Sonos, AirPlay, F-Cast e Kodi, tudo pelo "Output".
- **Multi-room:** a mesma música em várias caixas ao mesmo tempo (Snapcast, grupos de Cast e
  Sonos), cada uma com seu volume.
- **"ykwim Connect":** um aparelho controla o outro na mesma rede (o celular controla o PC).
- **"Handoff":** passa a música do celular pro PC (ou ao contrário) no mesmo segundo.
- **"Web remote":** abre um endereço no navegador de qualquer aparelho da rede e controla por
  lá.

## 21. 🆕 Biblioteca local e servidores

- Lê as músicas do celular: FLAC, ALAC, Opus, OGG, MP3, AAC/M4A, WAV, AIFF, APE, WavPack, TAK,
  MKA e DSD (`.dsf`/`.dff`); folhas CUE; tags ReplayGain.
- Escolhe pastas, exclui pastas e ignora arquivos pequenos ou curtos (áudio do WhatsApp).
- Separadores de artista e gênero (`;`, `/`, `feat.`), com o "feat." virando artista próprio.
- **Editor de tags:** um ou vários de uma vez; "Auto-tag" busca no MusicBrainz e no Discogs, e
  reconhece arquivo sem nome pelo som (AcoustID).
- Baixa as capas que faltam e usa o `folder.jpg` da pasta.
- **Servidores** (Jellyfin, Plex, Emby, Subsonic…): offline primeiro, guarda a biblioteca e
  sincroniza quando tem rede; pede pro servidor converter quando a internet tá fraca.
- **"One library":** a mesma música em várias fontes vira uma só, e toca da melhor (local,
  depois servidor, depois streaming, ou a de melhor qualidade).

## 22. 🆕 Reconhecer música

- **"What's playing?":** escuta o som em volta e diz que música é (Shazam, AudD ou ACRCloud, pelo
  plugin).
- **"Hum to search":** cantarola, assovia ou canta um pedaço.
- Histórico das reconhecidas, com "Add to playlist".
- Atalho no ícone, bloco nas Configurações rápidas e widget.
- O microfone só liga quando tu toca no botão.

## 23. 🆕 IA (tudo opcional)

Funciona com tua chave (OpenAI, Gemini, OpenRouter, Groq, Mistral) ou com modelo rodando no teu
PC (Ollama, LM Studio). Sem chave, nada disso aparece.

- **"Ask ykwim":** pede do teu jeito ("põe umas pra lavar louça", "tira as lentas da fila",
  "quem produziu esse disco?"); ele monta a fila, a playlist ou responde.
- **"AI playlist":** playlist por texto ou voz, com nome e capa, usando teu histórico.
- **"Host":** a voz entre as músicas (seção 6).
- **"Why I'd like it":** explica por que uma música ou podcast combina contigo.
- **"My taste":** um resumo do teu gosto em texto, pra compartilhar.
- Tradução de letras (seção 10) e "Recap" de audiolivro (seção 19).
- Mostra o que foi mandado pra IA e deixa apagar o histórico de pedidos.

## 24. 🆕 Privacidade

- Tudo fica no celular por padrão; nenhuma estatística sai sem tu mandar.
- "App lock": PIN ou digital pra abrir o app.
- Esconder título e capa na tela de bloqueio.
- Proxy (HTTP ou SOCKS) geral ou por plugin, e DNS seguro (DoH), pra quando um serviço não
  funciona no teu país.
- "Permissions" por plugin (seção 1) e "Network" (seção 15).
- "Private session" ganha "Turn off after 6 hours".

## 25. 🆕 Acessibilidade

- Todos os botões com nome pro TalkBack.
- Texto grande sem quebrar a tela, e "High contrast".
- "Simple mode": botões grandes e só o básico (pra criança ou pra quem não se dá bem com
  celular).
- Controle por voz e pelos botões do fone.
- Legendas nos vídeos e nos podcasts com transcrição.

## 26. 🆕 Outras plataformas (plano)

- **PC (Windows, macOS, Linux):** teclas de mídia, atalhos globais, mini player flutuante sempre
  por cima, ícone na bandeja, arrastar arquivos pra fila, controles do sistema (SMTC no Windows,
  MPRIS no Linux).
- **iPhone e iPad:** CarPlay, widgets, Live Activities, Ilha Dinâmica, tela de bloqueio e
  StandBy.
- **Relógio (Wear OS):** controles, tile, baixar músicas pro relógio e tocar sem o celular.
- **TV (Android TV/Google TV):** tela pro controle remoto, e "Sing mode" com o celular de
  microfone.
- **Navegador:** o "Web remote" (seção 20).

## 27. 🆕 Automação

- **"Routines":** "conectou no carro, toca 'Drive'"; "22h, liga o sleep timer"; "bateria abaixo
  de 15%, desliga o visualizador"; "no Wi-Fi de casa, manda pra caixa da sala".
- **Tags NFC:** grava uma tag que toca um álbum ou playlist quando encosta o celular (dá pra
  colar no vinil de verdade).
- Intents e plugin pro Tasker e MacroDroid (play, pause, tocar playlist X, mudar o Mood), e
  eventos (mudou de música, curtiu, pulou) pros plugins `evt`.
- Funciona com os Modos e Rotinas do Android e da Samsung.

## 28. 🆕 Pra quem faz plugin

- **APIs novas:** HTTP com cookies e proxy, guardar dados, segredos criptografados, webview pra
  login, códigos TOTP (2FA), timers, formulário de configuração pronto, notificações, controle
  do player e da fila, ler a biblioteca (com permissão) e mandar músicas pro Co-DJ.
- **Interfaces por função:** fonte, stream, letra, capa, metadados, scrobble, cast, efeito de
  áudio, IA e podcast. O plugin diz o que implementa e isso aparece no "Can do".
- **Ferramentas:**
  - SDK com tipos em TypeScript.
  - CLI `ykwim-plugin`: `init`, `build`, `pack` (gera o `.yk`) e `sign`.
  - "Developer mode" no app: instala pelo Wi-Fi, recarrega sozinho quando salva, console ao
    vivo.
  - Assinatura de plugins e repos, com aviso quando a assinatura muda.

## 🆕 Fontes e APIs (resumo)

| Serviço | Pra quê | Precisa de conta ou chave? |
|---|---|---|
| YouTube / YouTube Music (InnerTube, NewPipe Extractor) | busca, stream, home, rádio, login | Não (login opcional) |
| Piped / Invidious | stream reserva do YouTube | Não |
| SoundCloud | busca e stream | Não |
| Bandcamp | busca e stream | Não |
| Audius | busca e stream | Não |
| Jamendo | música livre | Chave grátis |
| Internet Archive | shows gravados e acervo livre | Não |
| JioSaavn | catálogo indiano | Não |
| Deezer | busca, capas grandes, stream | Conta pra stream |
| Spotify | links, metadados, letras, Canvas | Conta pra letras e Canvas |
| Apple Music (MusicKit) | catálogo, letras, capa animada | Assinatura |
| Tidal | stream lossless e Atmos | Assinatura |
| Qobuz | stream hi-res e encarte | Assinatura |
| Subsonic / OpenSubsonic (Navidrome, Gonic, Airsonic, LMS) | servidor próprio | Teu servidor |
| Jellyfin, Plex, Emby, Ampache, Funkwhale, Kodi | servidor próprio | Teu servidor |
| Audiobookshelf | audiolivros e podcasts | Teu servidor |
| SMB, WebDAV, FTP/SFTP, Nextcloud | pastas na rede | Teu login |
| Google Drive, Dropbox, OneDrive, pCloud, Box | nuvem | Tua conta |
| Radio Browser | rádios da internet | Não |
| Podcast Index, iTunes Search, RSS | podcasts | Chave grátis (Podcast Index) |
| gpodder.net | sync de podcasts | Conta |
| Better Lyrics, Kugou, NetEase, LRCLIB | letras sincronizadas | Não |
| LyricsPlus | letra por palavra e sílaba | Não |
| Musixmatch | letras e tradução | Conta |
| Genius | letra e explicação | Chave grátis |
| QQ Music | letras (asiáticas) | Não |
| MusicBrainz + Cover Art Archive | metadados e capas | Não |
| Discogs | créditos e edições | Chave grátis |
| AcoustID | reconhecer arquivo pelo som | Chave grátis |
| TheAudioDB, Fanart.tv | fotos e logos de artista | Chave grátis |
| Wikipedia / Wikidata | bio | Não |
| Last.fm | scrobble, bio, tags, similares | Chave |
| ListenBrainz | scrobble e recomendações | Token |
| Libre.fm, Maloja | scrobble | Conta ou teu servidor |
| stats.fm | importar histórico | Conta |
| SponsorBlock | pular trechos | Não |
| Return YouTube Dislike | curtidas e não curtidas | Não |
| DeArrow | títulos e capas da comunidade | Não |
| Odesli (song.link) | converter links entre serviços | Não |
| Bandsintown, Songkick | shows | Chave |
| Shazam, AudD, ACRCloud | reconhecer música | Chave (AudD e ACRCloud) |
| Google Tradutor, DeepL, LibreTranslate | tradução | Chave (DeepL) |
| OpenAI, Gemini, OpenRouter, Groq, Mistral | IA | Chave |
| Ollama, LM Studio | IA no teu PC | Não |
| Discord | Rich presence | Login |
| Google Cast, DLNA/UPnP, Sonos, AirPlay, F-Cast, Snapcast | tocar em outros aparelhos | Não |
| AutoEq | perfis de fone | Não |
| projectM | visualizador MilkDrop | Não |

## Ainda não tem

Os itens da lista antiga viraram 🆕: explorar por mood, gênero e lançamentos (17), arrastar o
mini player (5), salvar fila como playlist (8), economia de dados (9), download automático das
curtidas (12), cast (20), podcasts (19), reconhecer música (22) e Material 3 (14). Sobrou:

- Plugins xtm extremos (o tipo existe, mas nenhum plugin usa ainda).
- Comprar música dentro do app (Bandcamp e lojas); por enquanto só abre o site.
- Subir tuas músicas pra uma nuvem do próprio ykwim.
- Remix com IA de músicas de artistas (precisa de licença das gravadoras).
- Rádio ao vivo em que tu vira DJ e qualquer um ouve.
- Apps de PC, iPhone, relógio e TV: a seção 26 é o plano, nada foi feito.
