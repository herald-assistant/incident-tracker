# AGENTS

## Zakres

Ten katalog zawiera dedykowane feature'y analityczne zbudowane na reusable
warstwach: `aiplatform`, `agenttools`, `integrations`, `shared` i `common`.

Obecnie pierwszym feature'em byl `incidentanalysis`, a kolejne dostepne
analizy to flow explorer, change verification i runtime configuration
verification. Docelowo obok nich moga powstac kolejne analizy systemowe, np.
natural-language data diagnostics.

## Zasady

- `features.systemassistant` jest konfigurowalnym chat-first use case'em, nie
  analizą initial/report-first. Posiada bieżący zestaw konfiguracji i jedną sesję SDK
  wznawianą w kolejnych turach rozmowy; reusable OpenAPI pozostaje w integrations/agenttools, a shared
  modele i UI rozmowy są reuse'owane. Nie kopiuj tego wyjątku do analiz.

- Przed utworzeniem feature'a albo zmiana L1-L3 istniejacego feature'a
  przeczytaj `docs/architecture/analysis-feature-delivery-playbook.md` i
  wykonaj baseline/conformance delta wymagane dla tego poziomu.
- Feature moze zalezec od platformy AI, reusable tools, integracji oraz malych
  kontraktow shared/common.
- Platforma AI, tools, integracje, shared i common nie moga importowac
  `features.*`.
- `features.incidentanalysis` jest wlascicielem incident promptu, digestu,
  response parsera, coverage heurystyk, incident tool policy,
  hidden tool contextu i mapowania incident artifacts na platformowy run
  request oraz user-facing tool evidence.
- Nie traktuj `features.incidentanalysis` jako generycznego core dla kolejnych
  analiz. Nowy feature powinien dostarczyc wlasny prompt, skille, policy,
  hidden context i kontrakt odpowiedzi.
- Nowy feature nie powinien importowac `features.incidentanalysis`; reuse ma
  isc przez `aiplatform`, `agenttools`, `integrations`, `shared` i `common`.
- `features.operationalcontextassistance` posiada prowadzenie operatora,
  prompt, draft i decyzje o propozycjach. Neutralne
  `integrations.operationalcontext` posiada walidacje i zapis katalogu; AI nie
  dostaje mutation tools ani prawa do samodzielnej publikacji YAML.
- Kontrakty zasilajace przekrojowe UI, np. kroki runu, referencje evidence,
  wiadomosci follow-up, usage/cost, aktywnosc AI i feedback tooli, powinny
  mieszkac w `shared` jezeli sa uzywane przez wiecej niz jeden feature. Nowy
  feature nie powinien tworzyc lokalnego DTO tylko dlatego, ze pierwszy
  wlasciciel kontraktu byl incidentowy albo flow-explorerowy.
- Glowny result contract pozostaje feature-specific, ale drobniejsze elementy
  prezentacji wyniku powinny byc modelowane tak, zeby frontend mogl reuse'owac
  wspolne komponenty i znane wzorce UX.
- Feature z reczna edycja `AnalysisReport` musi po walidacji ponownie
  projektowac publiczny result, zapisac oba obrazy razem i przekazac znacznik
  korekty do nastepnego follow-up. Edycja nie moze zmieniac metadata ani
  evidence, a import bez continuation pozostaje read-only.
- URL-e publiczne moga nadal uzywac product-facing nazwy `analysis`, nawet gdy
  implementacja Javy mieszka pod `features.incidentanalysis`.

## Stan Przejsciowy

- `features.incidentanalysis.ai.copilot.preparation` zawiera przeniesione
  incident preparation dla initial/follow-up runow Copilota.
- `features.incidentanalysis.ai.initial` i
  `features.incidentanalysis.ai.chat` zawieraja kontrakty AI obecnego
  incident flow.
- `features.incidentanalysis.ai.copilot.coverage` zawiera incident-specific
  coverage/gap evaluation.
- `features.incidentanalysis.ai.copilot.response` zawiera incidentowy
  JSON-only response contract i parser.
- `features.incidentanalysis.ai.copilot.tools` zawiera incident-specific
  GitLab/DB tool evidence capture nad generycznymi eventami invocation.
- `features.incidentanalysis.flow` zawiera glowna orkiestracje runtime
  analizy incydentu.
- `features.incidentanalysis.job` zawiera job API, state i follow-up chat dla
  analizy incydentu.
- `features.uiexplorer.ai.chat` oraz `features.uiexplorer.job` posiadaja
  merytoryke i orchestration read-only follow-up chatu UI Explorera. Reuse
  obejmuje neutralny stan wiadomosci/capture i guard operacji, bez przenoszenia
  promptu, policy ani prywatnego scope'u do `shared`.
- Produkcyjny i testowy root `analysis.*` jest zamkniety. Nie dodawaj tam
  nowych klas, testow ani lokalnych instrukcji; nowe elementy feature'a trzymaj
  pod `features.*`, a reusable capability w `integrations`, `agenttools`,
  `aiplatform`, `shared` albo `common`.

## Weryfikacja

- `PackageDependencyGuardTest` pilnuje, zeby reusable warstwy nie importowaly
  `features.*`.
