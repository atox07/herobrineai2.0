# HerobrineAI Forge

Mod di regia per **Minecraft Forge 1.7.10**, build **10.13.4.1614**, con **Java 8**. Include NPC umanoidi personalizzabili, dialoghi in chat e scene a tempo. Funziona in singleplayer e richiede lo stesso JAR sul server e sui client in multiplayer.

## Installazione

1. Apri **Actions → Build HerobrineAI Forge → Run workflow** sul ramo `main`.
2. Scarica l'artifact **HerobrineAI-Forge-1.7.10**, estrai il JAR e mettilo in `mods/`.
3. Apri un mondo con i trucchi abilitati o collegati come operatore. Premi **F7** per aprire il pannello di regia. Puoi cambiare il tasto nei controlli.

Build locale con JDK 8: `./gradlew --no-daemon setupCIWorkspace build`. Il JAR reoffuscato si trova in `build/libs/`.

## Menu F7

| Scheda | Controlli |
| --- | --- |
| **Personaggi** | Skin, anteprima, spawn, volo, apparizione, sparizione, movimento, particelle, chat e inventario. |
| **Poteri** | Autonoma e altre modalità, bersaglio, sguardo continuo, nome sopra la testa, barra boss, fulmini ed esplosioni singoli o in loop, invincibilità, equipaggiamento e pose. |
| **Infestaz.** | Infestazione naturale o a tempo, stato, torce di redstone, alberi spogli, jumpscare e altri eventi. Puoi scegliere il giocatore bersaglio. |
| **Registra** | Registra una ripresa, salvala o scartala, e riproducila con l'NPC selezionato. |
| **Sequenze** | Scene e dialoghi a tempo. |

Per registrare, genera o seleziona un NPC, apri **Registra**, scrivi un nome e premi **Inizia ripresa**. Il tuo avatar appare come l'NPC mentre continui a controllare il tuo personaggio. In terza persona puoi vedere il travestimento con **F5**. Premi di nuovo **F7** per salvare, poi seleziona la ripresa e premi **Avvia**. Puoi riutilizzare la ripresa con un altro NPC.

La ripresa conserva fino a cinque minuti di posizione, direzione, salti, corsa, accovacciamento, colpi del braccio, posa d'uso e oggetto in mano. La riproduzione ricrea queste pose e animazioni. I colpi registrati sono visivi e non ripetono danni, modifiche del terreno o comandi. I file sono in `mods/HerobrineAI/recordings/`. Usa la dimensione originale e tieni caricati i chunk del percorso.


### Bersagli e vita dell'NPC

In **F7 → Poteri → Modalità**, scegli l'NPC e usa le frecce di **Bersaglio** per selezionare un giocatore collegato nella stessa dimensione. **Segui** lo segue, **Ostile** lo insegue per attaccarlo e **Jumpscare NPC** fa apparire davanti a lui una copia temporanea dell'NPC scelto, con pelle ed equipaggiamento. Puoi aggiornare la lista senza chiudere il menu. L'NPC originale resta al suo posto.

In **F7 → Poteri → Vita** puoi vedere gli HP. Scrivi `100` e premi **Imposta HP** per portare la vita massima e quella attuale a 100, oppure `100 60` per avere 60 HP su 100. Il massimo impostabile è 1024 HP. L'invincibilità si controlla dalla scheda **Effetti**.

```text
/hb jumpscare fantasma NomeGiocatore
/hb follow fantasma NomeGiocatore
/hb hostile fantasma NomeGiocatore
/hb health fantasma 100 60
```

### Inventario dell'NPC

In **F7 → Personaggi**, seleziona l'NPC e premi **Inventario**. Puoi anche usare `/hb inventory <npc>`. Trascina un'arma o un oggetto dal tuo inventario allo slot **Mano** per farlo impugnare, oppure spostalo nello zaino da 27 slot. Le quattro caselle armatura usano le compatibilità dichiarate dagli oggetti Forge. Puoi trasferire oggetti di altre mod installate mantenendo incantesimi, danni e dati NBT. I contenuti e l'equipaggiamento si salvano con l'NPC.

Con **Shift + clic** l'armatura va nello slot compatibile se libero e gli altri oggetti vanno nello zaino. L'inventario richiede i permessi di regia e si blocca durante la riproduzione, quando la mano mostra gli oggetti della ripresa. Equipaggiare un'arma di un'altra mod la rende visibile in mano. Le abilità e i meccanismi di fuoco dipendono da come quella mod li implementa.


## Prima scena

Incolla questi comandi in gioco:

```text
/hb spawn herobrine as fantasma
/hb particle fantasma #a03cff 8 6 0.6 0 0.9 add
/hb say fantasma Il Pandemonium è iniziato.
/hb vanish fantasma
```

Dalla v0.4.0, `/hb spawn` e il pulsante **Genera** creano l'NPC circa quattro blocchi davanti al giocatore, già sospeso, invincibile e con il fumo grigio di default. L'altezza predefinita è 1,4 blocchi e si può cambiare con `hoverHeight`. `front TuoNome 3` usa un'altezza esplicita, mentre `at x y z` usa le coordinate esatte. Gli NPC resistono alle spinte dei giocatori. `/hb fly fantasma off` toglie la levitazione e `/hb invulnerable fantasma false` rende l'NPC vulnerabile. `particle … add` conserva gli altri strati. Esempio: `/hb particle fantasma portal 8 6 0.6 120 0.9 add` aggiunge portale per 6 secondi. Gli argomenti sono quantità, intervallo in tick, raggio, durata in tick (0 per durata illimitata) e altezza dell'emissione. Si possono usare fino a quattro strati per NPC, particelle vanilla 1.7.10 e colori `#RRGGBB`. `/hb particle fantasma off` spegne gli effetti continui.

Usa `/hb help` per l'elenco completo. `/hb list` mostra alias o UUID. Se ci sono più NPC con lo stesso profilo, usa un alias o UUID per i comandi individuali. `list` e `removeall` agiscono sugli NPC nei chunk caricati della dimensione corrente.

Per spostare un NPC in volo usa `/hb fly fantasma on` e poi `/hb move fantasma ~ ~3 ~`. Se lo avevi bloccato, usa prima `/hb freeze fantasma false`. Si può anche alzarlo istantaneamente con `/hb fly fantasma on 1`. I comandi `float` precedenti continuano a funzionare. La modalità `manual` lascia il controllo al regista. `autonomous` usa le apparizioni e le sparizioni del comportamento di infestazione, `follow` e `hostile` accettano un giocatore o un NPC, `idle` ferma le azioni, `passive` evita attacchi, `floating` mantiene l'NPC sospeso e `scripted` permette di controllarlo da una scena senza iniziative autonome.

## Fulmini ed esplosioni

| Comando | Effetto |
| --- | --- |
| `/hb lightning fantasma` | Un fulmine nella posizione attuale dell'NPC. |
| `/hb lightning fantasma loop 40` | Un fulmine subito, poi uno ogni 40 tick, circa 2 secondi. |
| `/hb lightning fantasma off` | Ferma i prossimi fulmini di questo NPC. |
| `/hb explode fantasma` | Una singola esplosione di potenza 2 senza distruggere blocchi. |
| `/hb explode fantasma loop 60 2 false` | Un'esplosione subito, poi una ogni 60 tick, circa 3 secondi. |
| `/hb explode fantasma off` | Ferma le prossime esplosioni di questo NPC. |

Gli intervalli vanno da 20 a 12.000 tick. I loop sono indipendenti, seguono l'NPC e si sospendono quando è invisibile. Si spengono quando l'NPC viene rimosso o scaricato. I fulmini sono quelli vanilla e possono incendiare blocchi. L'ultimo parametro di `explode … loop` abilita la distruzione dei blocchi quando impostato su `true`; le esplosioni possono comunque danneggiare altri personaggi o giocatori.

## Skin e profili

Dal primo avvio di Minecraft con la v0.3.0, la mod crea `mods/HerobrineAI/` nell'istanza attiva, con `skins/`, `characters/`, `dialogues/`, `scenes/` e `config.json`. Su un server dedicato si usa il percorso `mods/HerobrineAI/` del server. Se esiste la cartella precedente `HerobrineAI/` accanto a `mods/`, all'avvio i file mancanti vengono copiati una volta nel nuovo percorso, senza sovrascrivere file già presenti. I client ricevono le texture dal server e le conservano in cache per hash.

Metti `mia_skin.png` in `mods/HerobrineAI/skins/` e lancia `/hb spawn mia_skin`. Per aggiornare una skin già in uso, esegui `/hb reload` o usa **Ricarica** nel pannello. Sono supportate PNG 64×32 e 64×64 a braccia classiche da 4 pixel, con i livelli trasparenti delle skin moderne. Gli ID dei file ammettono lettere ASCII, cifre, trattini e trattini bassi. Le skin incluse sono disegni originali del progetto.

Un file `characters/guardiano.json` può personalizzare il personaggio. Le modifiche ai profili si applicano ai nuovi NPC. Gli NPC già generati salvano le proprie impostazioni nel mondo.

```json
{
  "name": "Guardiano",
  "skin": "mia_skin",
  "nameColor": "dark_purple",
  "chatColor": "light_purple",
  "health": 40,
  "damage": 6,
  "speed": 0.3,
  "scale": 1.1,
  "mode": "manual",
  "floating": true,
  "invulnerable": true,
  "showName": true,
  "equipment": {"hand": "minecraft:iron_sword", "head": "minecraft:iron_helmet"},
  "particles": ["smoke", "#a03cff"]
}
```

Da F7, le frecce scorrono skin, NPC e sequenze. Il campo del pannello **Personaggi** accetta una battuta per **Parla**, le coordinate per **Muovi** e **Teletrasp.**, un bersaglio per **Attacca** o i parametri delle particelle per **Applica**. Con il campo vuoto, **Applica** usa la particella indicata sotto l'anteprima.

## Altare di Herobrine

1. Costruisci una piattaforma piena **3×3 con 9 blocchi d'oro**.
2. Metti **1 netherrack sopra il blocco centrale** e **4 torce di redstone in piedi sopra gli angoli**.
3. Usa l'acciarino sulla **faccia superiore della netherrack** per accenderla. L'altare funziona nelle dimensioni con cielo, come l'Overworld.

All'accensione cade un fulmine sull'altare. Dopo circa due secondi parte il temporale e arrivano altri quattro fulmini. Herobrine appare circa tre blocchi davanti a chi ha acceso l'altare, alla stessa quota dei piedi del giocatore, e sparisce in una colonna di fumo. I fulmini del rituale sono effetti visivi e sonori, mentre il temporale è quello del mondo. L'apparizione richiede spazio libero lungo la direzione orizzontale in cui è rivolto il giocatore.

A fine rito parte l'infestazione naturale, con incontri ravvicinati o attese fino a due giorni di gioco. Il mondo salva l'attivazione. Per ripetere la scena, spegni l'infestazione con `/hb haunting off`, spegni il fuoco sulla netherrack e riaccendilo.

## Infestazioni automatiche

Usa `/hb haunting on` nella dimensione che vuoi infestare. La modalità rimane attiva anche dopo il riavvio del mondo. Non serve generare Herobrine a mano. Il comando richiede i permessi di regia.

| Comando | Effetto |
| --- | --- |
| `/hb haunting on` | Attiva o ripristina il ritmo naturale nella dimensione corrente. |
| `/hb haunting on 10 25` | Attiva la modalità con un tiro casuale ogni 10–25 secondi di gioco. |
| `/hb haunting status` | Mostra lo stato e il ritmo selezionato. |
| `/hb haunting off` | Ferma i nuovi eventi e chiude l'incontro in corso. |

Nel ritmo naturale l'attesa normale va da un quarto di giornata al 90% di una giornata di Minecraft. Il 30% delle attese dura da uno a due giorni di gioco. Dopo ogni incontro c'è anche il 20% di possibilità che il successivo inizi dopo appena 20–60 secondi di gioco. L'attesa viene salvata insieme al mondo e si basa sui tick trascorsi, quindi dormire o cambiare l'ora a comando non la fa scattare in anticipo. Le dimensioni aggiornate dalla v0.2.0 che usavano i 45–120 secondi standard passano al ritmo naturale. Gli altri intervalli personalizzati vengono mantenuti.

Ogni incontro seleziona un giocatore nella dimensione e può far apparire Herobrine, mandare suoni di Ghast, Wither o porte, spezzare una torcia vicina, oppure generare un lupo ostile o un pipistrello. Con un intervallo in secondi, il tiro può anche finire senza un evento. Gli incontri visivi possono combinare apparizioni, suoni e animali. Herobrine svanisce col fumo e l'apparizione automatica è temporanea. Gli animali già generati restano nel mondo.

Da v0.3.0 si aggiungono tre eventi. **Redstone** fa comparire fino a tre torce di redstone sul terreno vicino. **Albero spoglio** toglie la chioma naturale di un albero vanilla nella zona, lasciando tronco e foglie piazzate a mano. **Jumpscare** fa apparire Herobrine per poco più di un secondo a circa due o tre blocchi davanti al bersaglio, con un urlo vicino e fumo alla sparizione. L'apparizione richiede una linea di vista libera e spazio per l'NPC.

Per provare subito un effetto, usa `/hb haunting cue redstone`, `/hb haunting cue tree` vicino a un albero oppure `/hb haunting cue jumpscare`. Puoi aggiungere il nome di un altro giocatore nella stessa dimensione. Gli eventi manuali funzionano anche se il sorteggio automatico è spento.

In `mods/HerobrineAI/config.json`, controlla i singoli effetti con `hauntTorches`, `hauntWolves`, `hauntBats`, `hauntLightning` (fulmini reali a distanza, disattivati inizialmente) e `hauntTorchRadius` (5 blocchi di default). Le nuove opzioni `hauntRedstone`, `hauntLeaflessTrees` e `hauntJumpscares` controllano i rispettivi sorteggi automatici. Puoi aggiungere le chiavi ai file delle versioni precedenti e applicarle con `/hb reload`. Gli interventi sul terreno rispettano la protezione spawn e gli eventi Forge di piazzamento o rottura. Lupi e pipistrelli rispettano `doMobSpawning` e i lupi sono esclusi in Pacifica.

## Scene e dialoghi

Le sequenze usano tick di gioco. Dal pannello **Sequenze** puoi accodare eventi e avviare, mettere in pausa, riprendere, ripetere o fermare la riproduzione. I file JSON consentono di modificare o riordinare gli eventi esistenti.

```text
/hb scene add intro 0 hb spawn herobrine as fantasma front TuoNome 1.4
/hb scene add intro 20 hb float fantasma true
/hb scene add intro 60 hb say fantasma È iniziato.
/hb scene add intro 140 hb vanish fantasma
/hb scene play intro
/hb dialogue add finale 0 fantasma * Non puoi fermarlo.
/hb dialogue add finale 80 fantasma TuoNome Hai ancora tempo.
/hb dialogue play finale
```

`scenes/intro.json` usa `{"events":[{"tick":0,"command":"hb appear fantasma"}]}`. `dialogues/finale.json` usa `{"events":[{"tick":0,"actor":"fantasma","recipient":"*","text":"Non puoi fermarlo."}]}`. Come destinatario usa `*` per la chat globale o il nome di un giocatore della dimensione corrente. Le scene eseguono i comandi con i permessi del regista, comprese le altre mod installate. Una sequenza in gioco si ferma se il regista si disconnette, perde i permessi o cambia dimensione.

`/hb scene trigger intro 100 65 200 8` arma un trigger che parte quando il regista entra nel raggio. Si può salvare nella scena un oggetto `"trigger":{"x":100,"y":65,"z":200,"radius":8}` e armarlo con `/hb scene trigger intro`. I trigger armati restano attivi per la sessione del regista. `/hb scene disarm intro` li disattiva.

## Compatibilità con il plugin storico

Riferimento comportamentale: [HerobrineAI di jakub1221](https://github.com/jakub1221/HerobrineAI). Il sorgente allegato usa Bukkit/CraftBukkit, NPC server-side con pacchetti da falso giocatore, eventi AI selezionati dal server e configurazione YAML. Questa versione usa Forge, un'unica entità nativa e file JSON. L'archivio di riferimento non conteneva una licenza esplicita, quindi il progetto implementa i comportamenti con codice proprio, senza ridistribuirne sorgente, dipendenze, mappe o schemi.

`/hb-ai` è un alias di `/hb`. Le forme storiche di `attack`, `haunt`, `position`, `cancel`, `allworlds`, `reload` e gli otto eventi mirati sono disponibili. Le strutture sono ricostruzioni originali a blocchi vanilla. `graveyard` crea un cimitero nella dimensione corrente e `allworlds` elenca gli attori caricati per dimensione. `curse` applica una raffica di effetti, senza il timer di veleno ricorrente del plugin.

La modalità autonoma riprende la parte di infestazione con apparizioni, suoni e sparizioni. Con la modalità per dimensione tornano il tiro casuale del plugin, le raffiche di suoni, gli animali e la rottura delle torce. Restano fuori la dimensione cimitero con ritorno automatico, i totem, le tabelle YAML originali, le integrazioni Bukkit, gli artefatti speciali, e gli eventi autonomi con libri, cartelli o strutture. La GUI permette di aggiungere eventi, mentre la modifica e la rimozione dei singoli eventi si fanno via JSON. Le azioni vanilla come sparare con l'arco o consumare cibo possono essere coordinate con comandi di scena, mentre il comando `use` imposta la posa di utilizzo.
