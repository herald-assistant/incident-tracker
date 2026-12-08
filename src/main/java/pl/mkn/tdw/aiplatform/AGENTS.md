# AGENTS

## Zakres

Ten katalog zawiera neutralna platforme uruchamiania AI, niezalezna od
konkretnego feature'a analitycznego.

Obecnie obejmuje:

- `copilot/runtime/`
  techniczny runtime Copilot SDK: properties, model listing, skill runtime
  loading, `CopilotRunRequest`, `CopilotPreparedSession`,
  `CopilotSessionConfigRequest`, rendered artifacts oraz factory budujace
  `SessionConfig` i `MessageOptions`. Build przypina Java SDK 1.0.26 oraz
  minimalny Copilot CLI 1.0.57. Po `client.start()` runtime pobiera rzeczywista
  wersje CLI i protokolu przez `status.get`, publikuje
  `platform.copilot_runtime` i nie otwiera sesji dla starszego CLI.
- `copilot/runtime/options/`
  platformowy katalog modeli Copilota: provider, neutralne DTO i cache/fallback
  dla typed RPC `models.list`; pelne metadata capability/billing sa wewnetrznym
  source of truth takze dla polityki context tier, a publiczne API mapuje tylko
  pola potrzebne UI.
- `copilot/runtime/context/`
  neutralna polityka wyboru `long_context` przed create/resume: estymowany tryb
  `AUTO` korzysta z dynamicznych metadanych `runtime/options`, a feature moze
  zadeklarowac `LONG_CONTEXT_REQUIRED`. Platforma potwierdza efektywny tier
  przez typed RPC przed pierwszym `sendAndWait`, a user-visible lifecycle
  koreluje zazadanie i stan modelu z pierwszym rzeczywistym `tokenLimit` z
  `session.usage_info`. Po przekroczeniu runtime threshold platforma moze
  wykonac najwyzej jeden upgrade `abort -> close handle -> resume same
  sessionId -> session.options.update(contextTier=long_context)`; jawna,
  waska aktualizacja opcji nastepuje przed `model.getCurrent` i continuation.
  Initial prompt nie jest wysylany drugi raz, a
  report/tool evidence/tool budget stores pozostaja wspolne. Dla runtime
  resume w `AUTO` wartosc `contextTier=null` z `model.getCurrent` oznacza stan
  niepotwierdzony: continuation jest wysylane raz, a pierwszy
  `session.usage_info` potwierdza upgrade wzrostem `tokenLimit` albo publikuje
  ostrzezenie i pozostawia dokonczenie mechanizmowi compaction SDK. Nie
  podejmuj drugiej proby resume. Nie przywracaj
  blednego wariantu przez `setModel`. Progi, wykonanie SDK i rollback pozostaja
  mechanika platformy, a semantyczna potrzeba nalezy do feature'a.
  `LONG_CONTEXT_REQUIRED` jest twardym wymaganiem: znany model bez wsparcia,
  wylaczona polityka lub brak potwierdzenia tieru przez SDK blokuja run przed
  pierwszym promptem typowanym bledem. `context-tier.enabled=false` przywraca
  domyslny wybor tieru tylko dla `AUTO`; pelny rollback progow CLI wymaga tez
  jawnego ustawienia infinite sessions na background 80% i buffer 95%.
  Create i resume musza dostawac ten sam jawny `InfiniteSessionConfig`.
  Zachowaj kolejnosc: runtime upgrade 90%, background compaction 95% i
  `bufferExhaustionThreshold` 98%; walidacja ma odrzucac konfiguracje, w ktorej
  compaction moze wyprzedzic upgrade. Nie przywracaj `infiniteSessions=null`,
  bo oznacza to zaleznosc od zmiennych domyslow CLI.
- `copilot/runtime/execution/`
  platformowe uruchamianie `CopilotPreparedSession`: lifecycle klienta/sesji,
  event logging, controlled invocation exception oraz `CopilotExecutionResult`
  z trescia odpowiedzi i user-visible `AnalysisAiUsage`.
- `copilot/tools/context/`
  platformowa mechanika budowania hidden `ToolContext` oraz neutralny
  `CopilotToolSessionContext` przekazywany przez feature.
- `copilot/tools/CopilotSdkToolFactory`
  platformowa rejestracja Spring `ToolCallback` jako Copilot `ToolDefinition`.
  Przyjmuje tez dodatkowe callbacki jednej sesji, bez rejestracji ich jako
  globalnych `ToolCallbackProvider` i bez ekspozycji przez MCP server.
- `copilot/tools/CopilotToolInvocationHandler`
  neutralna granica wykonania Spring `ToolCallback`: policies, hidden context,
  eventy invocation, kontrolowany rejection i parsing wyniku dla SDK.
- `copilot/tools/events/`
  platformowe eventy invocation `Started`/`Finished`, outcome oraz publisher
  chroniacy runtime przed wyjatkami listenerow.
- `copilot/tools/policy/`
  neutralne kontrakty policy invocation, kontrolowany rejection oraz session
  validation.
- `copilot/tools/policy/budget/`
  platformowa budget policy, state, registry, properties oraz neutralny
  kontrakt decyzji.
- `copilot/tools/logging/`
  operacyjny listener logujacy request/result preview invocation.
- `copilot/tools/description/`
  neutralny kontrakt customizacji opisow tools; konkretne guidance dostarcza
  feature.
- `copilot/tools/evidence/`
  session-bound store publikujacy neutralne `AnalysisEvidenceSection` z wynikow
  tool invocation przez sink przekazany przez feature; przechowuje tez krotka
  historie invocation uzywana przez feedback capture.
- `copilot/tools/feedback/`
  platformowy tool `record_tool_feedback` oraz listener eventow invocation,
  ktory publikuje feedback jako sekcje `ai/tool-feedback` przez evidence
  store; nie dodawaj tu osobnego session store ani osobnego sinka runtime.
- `copilot/tools/output/`
  platformowy `tool_output_read_chunk` dla plików natywnego spill CLI.
  Create i resume wskazują wspólny prywatny katalog `tool-outputs` pod
  `copilot-home`. Katalog jest granicą odczytu również dla równoległych
  sesji. Limit odpowiedzi po serializacji to 8192 B UTF-8. Tool obsługuje
  kursor tekstowy i opcjonalny JSON Pointer. Brak pliku daje
  `OUTPUT_UNAVAILABLE` i instrukcję ponowienia wyłącznie dozwolonego odczytu.
- `copilot/tools/report/`
  platformowe report tools i session-bound store generycznego raportu
  analitycznego; trzyma tylko ostatni snapshot per `reportId` i nie zawiera
  semantyki konkretnego feature'a ani promptu. Duze sekcje sa czytane przez
  `report_read_section_chunk` w fragmentach UTF-8 ponizej progu fallbacku
  SDK; identyfikator raportu i allowlista sekcji pochodza z hidden context.

Nie obejmuje:

- incident promptu, digestu, coverage heurystyk ani response contract,
- job flow, follow-up API ani UI,
- evidence pipeline konkretnego feature'a,
- implementacji capability tools ani adapterow integracyjnych.

`CopilotInitialContextModelSelector` jest jawnym preflightem nowych sesji dla
konsumentow przekazujacych pare overflow model/effort. Wspoldzieli estymator
z polityka tieru, zachowuje zwykle limity modeli bez tieru i nie liczy drugi
raz inline artifacts. Pojemnosc, limity promptu, wsparcie tieru i effort
pochodza z dynamicznego katalogu. Publikuje decyzje przed prepare/create;
nie zna nazw feature'ow ani nie zmienia tresci promptu. Nie podpinaj go
globalnie do konsumentow bez konfiguracji overflow.

## Zasady

- `aiplatform.*` nie moze importowac `analysis.*`, `features.*` ani
  `integrations.*`.
- Opcjonalny neutralny `agenttools.content.ToolContentCallback` dostarcza tekst
  do policy/logging i binaria do wyniku SDK. Platforma nie rozpoznaje PDF/DOCX,
  nie pobiera plików i ich nie zapisuje; mapuje gotowe binaria bez umieszczania
  base64 w activity/logach aplikacji.
- Platforma moze zalezec od malych neutralnych kontraktow `shared.*`,
  `common.*`, neutralnych keys/nazw z `agenttools.*` oraz bibliotek
  SDK/technicznych.
- Runtime Copilota odczytuje aktualny fine-grained PAT przez
  `CopilotPatSource` z Workspace Settings. `CopilotClientOptions` dostaje
  jawny `githubToken` i `useLoggedInUser=false`; nie przywracaj fallbacku
  do credentials CLI ani wyboru trybu OAuth.
- Feature ma dostarczac prompt, opcjonalne guidance do uzycia skilli, available tools,
  hidden context, evidence sink i response handling jako parametry
  uruchomienia.
- Dla create i resume `CopilotSessionConfigFactory` domyślnie ustawia `SystemMessageMode.REPLACE`.
  Feature, który potrzebuje natywnych wskazówek narzędzi i katalogu skilli, może wybrać
  `CUSTOMIZE` przez `withNativeToolInstructions(...)` i podać własną treść `TOOL_EFFICIENCY`.
  Wspólne zasady zakresu zadania, użycia narzędzi i ochrony poświadczeń
  poprzedzają opcjonalne trwałe instrukcje feature'a. Platforma dołącza wskazówkę
  użycia `tool_output_read_chunk`. Preflight korzysta z tej samej konfiguracji sekcji co sesja.
- `CopilotSkillRuntimeLoader` traktuje packaged resources jako immutable seed i
  przy starcie dopisuje do persistent effective katalogu pod
  `${analysis.ai.copilot.copilot-home}/skills` tylko brakujace pliki. Save i
  restore atomowo podmieniaja pojedynczy effective `SKILL.md`.
  `SessionConfig.skillDirectories` i `ResumeSessionConfig.skillDirectories`
  dla sesyjnego SkillProvider System Assistant są puste. Provider dostarcza
  wyłącznie deskryptory i treść z przyjętej tury, jest wiązany na create/resume.
  Dla zwykłych skilli katalogowych oba ustawienia
  domyslnie dostaja ten sam pojedynczy root. Feature nie przekazuje katalogow
  ani list wybranych skilli; nie przywracaj selected roots ani selekcji per
  run. `skill` pozostaje domyslnie dostepny, ale feature moze jawnie wylaczyc
  skills wraz z katalogami, jesli osadza kompletna procedure w prompcie.
  Neutralne tools moga pozostac dostepne przez jawna allowliste; wylaczenie
  skills nie wylacza policy, hidden scope ani budzetow tych tools.
- Domyslny katalog roboczy Copilot CLI jest poza checkoutem aplikacji, zeby
  CLI nie ladowal root `AGENTS.md` TDW do system instructions. Wspolna sciezka
  trafia do klienta oraz create/resume, a deweloperski fallback zasobow skilli
  ma odrebny `skill-resource-project-directory`.
- Usage SDK pozostaje w `AnalysisAiUsage` w job state/UI. Jawna diagnostyka
  `analysis.ai.copilot.telemetry` jest domyślnie wyłączona. Po włączeniu zapisuje natywny JSONL dla każdego `sessionId`
  z `capture-content=true`. Fabryka klienta dobiera plik z ID tworzonej lub wznawianej sesji. Tryb `otlp-http` wysyła sygnały do Agent Scanner.
- Platforma nie moze zakladac `correlationId`, GitLaba, Database ani
  semantyki incident analysis jako stalego wymogu runtime.
- Jesli kiedys wydzielasz kolejny runtime element z dawnego obszaru Copilota,
  najpierw upewnij sie, ze nie wnosi incident-specific policy, coverage,
  promptu albo evidence mappingu.

## Weryfikacja

- `PackageDependencyGuardTest` pilnuje, zeby `aiplatform.*` nie importowalo
  warstw aplikacyjnych ani feature'ow.
- Rzeczywisty test pary SDK/CLI uruchamia sie jawnie przez
  `COPILOT_SDK_LIVE_TEST=true` oraz opcjonalne `COPILOT_CLI_PATH`
  i `COPILOT_TEST_MODEL`. PAT pochodzi z szyfrowanego `~/.tdw/settings`.
  Test pokrywa sekwencje
  `create + send -> abort -> resume(long_context) -> options.update ->
  model.getCurrent -> continuation` oraz potwierdza wzrost `tokenLimit`.
- Sam katalog modeli mozna sprawdzic bez tworzenia sesji i wysylania promptu:
  przy `COPILOT_SDK_LIVE_TEST=true` uruchom tylko
  `mvn -q '-Dtest=CopilotSdkContextTierLiveTest#shouldListModelCatalogWithoutStartingModelSession' test`.
  Test wypisuje wersje SDK/CLI i liczbe modeli, bez PAT i pelnego katalogu.

W trybie openai-compatible wybór endpointu, pobranie katalogu, poświadczenia i sprawdzenie odbiorcy sesji należą do platformy. Zasady są w docs/architecture/model-provider.md.
