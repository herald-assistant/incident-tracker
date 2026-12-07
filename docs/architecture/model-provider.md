# Dostawca modeli AI w TDW

Wybór dotyczy całej instancji TDW i zaczyna obowiązywać po restarcie. Domyślne ustawienie `analysis.ai.model-provider.mode=copilot` korzysta z modeli GitHub i tokenu PAT z Workspace Settings. Tryb `openai-compatible` używa tego samego runtime Copilot SDK dla narzędzi, skilli, raportów i historii. Żądania modelu są kierowane do skonfigurowanego endpointu. Uwierzytelnianie systemów źródłowych pozostaje w konfiguracji poszczególnych integracji.

## Konfiguracja

```properties
analysis.ai.model-provider.mode=openai-compatible
analysis.ai.model-provider.base-url=https://api.openai.com/v1
analysis.ai.model-provider.api-key=${TDW_MODEL_API_KEY}
```

Adres bazowy obejmuje prefiks API. TDW wywołuje `GET {base-url}/models` z nagłówkiem Bearer, a SDK wybiera protokół inferencji według `analysis.ai.model-provider.wire-api`. Domyślne `auto` wybiera Responses dla `https://api.openai.com/v1` oraz Chat Completions dla pozostałych adresów. Jawne `responses` lub `completions` pozwala dobrać protokół dla własnej bramy. Endpoint musi obsługiwać wiadomości i wywołania narzędzi wymagane przez dany feature. Model wybiera się w standardowym selektorze. Opcjonalny `analysis.ai.model-provider.default-model` służy wywołaniom korzystającym z domyślnego modelu. Nazwa musi występować w katalogu dostawcy. Adres i klucz można też podać przez `TDW_MODEL_PROVIDER_BASE_URL` i `TDW_MODEL_API_KEY`, tryb przez `TDW_MODEL_PROVIDER_MODE`, a model domyślny przez `TDW_MODEL_DEFAULT`.

Katalog operatora znajduje się pod `GET /api/analysis/ai/options`. TDW odczytuje identyfikatory z `data[].id` i pamięta poprawny wynik przez czas `analysis.ai.copilot.model-options-cache-ttl`. Pole `configured` pod `GET /api/analysis/ai/provider` oznacza gotowość konfiguracji poświadczeń. Odczyt katalogu sprawdza ich skuteczność u dostawcy. Workspace Settings i AI Models pokazują aktywny endpoint. Żaden z tych odczytów nie zwraca klucza.

## Modele dużego kontekstu i reasoning effort

Standardowy katalog nie podaje limitów ani poziomów reasoning effort. Dla modelu używanego w preflighcie podaj wartości wynikające ze specyfikacji konkretnego deploymentu. Przykład składni dla fikcyjnych identyfikatorów:

```properties
analysis.ai.model-provider.models[team-small].context-window-tokens=32000
analysis.ai.model-provider.models[team-small].max-prompt-tokens=24000
analysis.ai.model-provider.models[team-small].reasoning-efforts=low
analysis.ai.model-provider.models[team-large].context-window-tokens=160000
analysis.ai.model-provider.models[team-large].max-prompt-tokens=144000
analysis.ai.model-provider.models[team-large].long-context=true
analysis.ai.model-provider.models[team-large].reasoning-efforts=high
delivery-complexity-assessment.ai.default-model=team-small
delivery-complexity-assessment.ai.default-reasoning-effort=low
delivery-complexity-assessment.ai.long-context-model=team-large
delivery-complexity-assessment.ai.long-context-reasoning-effort=high
delivery-scope-complexity.ai.default-model=team-small
delivery-scope-complexity.ai.default-reasoning-effort=low
delivery-scope-complexity.ai.long-context-model=team-large
delivery-scope-complexity.ai.long-context-reasoning-effort=high
analysis.operational-context-assistance.ai.model=team-large
analysis.operational-context-assistance.ai.reasoning-effort=high
```

Przy zmianie dostawcy operator ustawia modele i reasoning effort bezpośrednio we właściwościach każdej funkcji. Te ustawienia obowiązują w obu trybach. Oba assessmenty Delivery zachowują własne pary modeli i dobierają model dla każdej jednostki. Release Summary również sprawdza pojemność wybranego modelu przed pierwszą sesją. Operational Context Assistance wymaga oznaczenia natywnie dużego okna. W tych ścieżkach TDW porównuje przygotowany prompt oraz rezerwę z limitami przed wysłaniem. Własny endpoint obsługuje natywne okno wskazanego modelu, a mechanizm dynamicznego tieru GitHub działa w trybie Copilot. Operator deklaruje tylko rzeczywiście obsługiwane poziomy reasoning effort.

## Historia, diagnostyka i powrót do Copilota

Runtime wiąże identyfikator sesji z odbiorcą danych w katalogu `model-provider-bindings` w Copilot home. Klucz nie jest częścią przypisania. Wznowienie u innego dostawcy lub na innym URL wymaga nowej rozmowy lub analizy. Zachowany wynik jest dostępny do odczytu. Usunięcie sesji w TDW sprząta jej przypisanie. Zdarzenie runtime identyfikuje dostawcę i endpoint. Usage i liczniki cache zależą od danych SDK. Katalog zgodny z OpenAI nie podaje stawek, więc nie przypisujemy mu cen z GitHub.

Aby wrócić do modeli GitHub, ustaw `mode=copilot`, dobierz modele i reasoning effort funkcji dla Copilota, sprawdź PAT w Workspace Settings i uruchom TDW ponownie.
