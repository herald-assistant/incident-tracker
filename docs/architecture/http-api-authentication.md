# Uwierzytelnianie wychodzących wywołań API

## Ownership

`integrations.httpauth` jest neutralną capability Basic, Bearer, OAuth2
Client Credentials, OIDC Authorization Code z PKCE i SCRIPT. Root zawiera
`HttpAuthenticationPort`, `OidcLoginPort`, `ScriptAuthTestPort` i `DomainCredentialPort`. Modele są w `contract`, transport
Spring OAuth2 Client / REST w `adapter.rest`, a cache i orkiestracja w `service`.
Integracja nie zna feature'a, MCP, Copilota ani lokalnego storage.

Pierwszym konsumentem jest System Assistant. Feature posiada katalog Auth,
walidację referencji, trwały zapis konfiguracji i operatorskie HTTP API.
`integrations.openapi` wykonuje request z jawnie przekazanym profilem;
`agenttools.openapi` przechowuje `OpenApiExecution` łączący operację
i profil poza input schema narzędzia. Neutralny SDK i osobny MCP korzystają
z tego samego wykonawcy. Globalny runtime Copilota pozostaje niezależny.

## Konfiguracja i zapis

Aktualny V1 ma `{apis, skills, profiles, authProfiles}`. API zawiera tylko
`id`, `name`, `yaml`. Profil zawiera `apiBindings` z parami `{apiId, authProfileId}`;
null oznacza No Auth. Nowe przypisanie API w profilu otrzymuje null. Jeden
kontrakt może być użyty w wielu profilach z różnymi poświadczeniami, bez kopii
YAML-a. Import całej konfiguracji zachowuje pary. Brak wskazanego Auth blokuje
zapis; nie ma fallbacku do No Auth. Brakujące API jest nadal pomijane.

`authProfiles` to maksymalnie 20 nazwanych obiektów. Każdy ma dokładne pola
`id`, `name`, `type`, `username`, `password`, `token`, `tokenUrl`, `clientId`,
`clientSecret`, `scopes`, `issuerUrl`, `redirectUri`, `clientAuthentication`, `scriptFileName`.
Pola nieużywane mają null. ID jest stabilnym identyfikatorem, nie rewizją.

| type | Ustawienia |
| --- | --- |
| SCRIPT | nazwa pliku .ps1 w katalogu domain-scripts |
| BASIC | username bez dwukropka, password |
| BEARER | token bez prefiksu Bearer i spacji |
| OAUTH2 | tokenUrl, clientId, clientSecret, opcjonalne scopes; client_secret_basic albo client_secret_post |
| OIDC | issuerUrl, clientId, scopes zawierające openid, redirectUri do callbacku TDW; klient publiczny: brak sekretu i none; klient poufny: sekret i Basic/post |

Dane z formularza trafiają do pliku `${tdw.workspace.directory}/system-assistant/store`, chronionego przez Windows DPAPI bieżącego użytkownika. GET, PUT oraz import/eksport V1 obejmują jawne wartości. Tokeny sesji OIDC pozostają w pamięci.

Konfiguracja i katalog publikowane są jako jedna decyzja z rollbackiem
nieudanego zapisu. Snapshot przyjętej tury zachowuje własne przypisania
i definicje. Kolejna tura i aktualny katalog MCP korzystają z bieżącego zapisu.
Profil System Assistant wskazuje pary API–Auth i skille. Chat wybiera profil;
nie wybiera poświadczeń dla poszczególnych wywołań. MCP ma oddzielny endpoint
`/api/openapi-tools/{profileId}/mcp` dla każdego profilu, z izolacją transportu,
sesji i katalogu. Adres wynika z ID profilu; UI go nie prezentuje. Nie istnieje
nieskopowany endpoint ani automatyczny wybór profilu. Usunięcie profilu
wyłącza jego endpoint i sesje; edycja zachowanego profilu aktualizuje katalog.

## Wykonanie

No Auth nie dodaje Authorization. Basic koduje username/password, Bearer
używa wprowadzonego tokenu. OAuth2 uzyskuje access token przez
client_credentials i cache'uje go do chwili bliskiej wygaśnięcia (15 s zapasu).
Cache jest pamięciowy, ograniczony do 128 definicji, a kluczem jest pełny
niezmienny profil, co izoluje także kolejne edycje tego samego ID.

Nagłówek jest dodawany wyłącznie do konkretnego requestu. Nie ma defaultowego
Authorization na współdzielonym builderze ani przekazywania go do innego API.
Docelowy URL wynika z operacji OpenAPI, nie z argumentów AI. Security metadata
w YAML dokumentują wymagania; nie wybierają ani nie zmieniają profilu operatora.
Importer obsługuje http basic/bearer, oauth2 i openIdConnect, waliduje nazwy
wymagań security, a selekcja domyka używane securitySchemes.
Podgląd Swagger pozostaje read-only i ukrywa własne przyciski autoryzacji;
poświadczenia konfiguruje się wyłącznie w formularzach zakładki Auth.

Brak zalogowania lub błąd token endpoint zwraca `AUTH_REQUIRED` bez wysłania
requestu biznesowego. HTTP 401/403 pozostają odpowiedzią źródłowego API.
Nie ma automatycznego retry requestu po błędzie auth ani po timeout.
Odnowienie tokenu następuje przed requestem. Redirecty API i klienta protokołu
są wyłączone. Connect/read timeout wynosi 3/8 s.

TLS API oraz klientów OAuth2/OIDC podlega istniejącej wspólnej fladze
`integrations.http.ignore-ssl-errors`. Domyślne false weryfikuje certyfikat
i nazwę hosta; true pomija obie kontrole lokalnie dla klientów backendu,
także discovery, token client credentials/code/refresh oraz pobierania JWKS.
Transport dostarcza `IntegrationRestClientBuilderFactory`: JDK HttpClient w obu
trybach, z obsługą PATCH i bez redirectów. True używa lokalnego SSLContext
z X509ExtendedTrustManager, który obsługuje także kontrole SSLEngine/Socket.
Aplikacja nie dodaje retry; JDK może ponawiać GET po niektórych zerwaniach
połączenia (także GET z efektem UNKNOWN). POST/PUT/PATCH/DELETE nie są ponawiane.
Pomijanie TLS nie wyłącza walidacji JWT, issuer/audience/nonce, state ani PKCE.
Nie zmienia domyślnego SSLContext, HostnameVerifier, truststore ani właściwości
JVM. Wymaga restartu; przeglądarka na stronie logowania dostawcy nadal ma
własną politykę certyfikatów. Nie ma zależności Apache, osobnego transportu
HttpURLConnection ani globalnego przypięcia spring.http.client.factory.

Wartości z katalogu Auth nie trafiają do promptu, input schema, tool evidence,
transkryptu ani eksportu rozmowy. Operatorski eksport konfiguracji jest
odrębnym, jawnym formatem. Nie przechwytujemy cookies strony Browser Tools.

## Metody domenowe w Workspace Settings

Instalacja może przygotować adresy API i pliki metod w katalogu `tdw-data/system-assistant/domain-scripts`. W Settings nazwy są widoczne bez rozszerzenia. Domyślne wartości w `application.properties`:

| Klucz | Nazwa pliku | Nagłówek dla wyniku `token` |
| --- | --- | --- |
| analysis.jira.domain-script-file-name | jira.ps1 | Authorization: Bearer |
| analysis.confluence.domain-script-file-name | confluence.ps1 | Authorization: Bearer |
| analysis.gitlab.domain-script-file-name | gitlab.ps1 | PRIVATE-TOKEN |
| integrations.gitlab.named.connections.runtime-config.domain-script-file-name | gitlab-runtime-config.ps1 | PRIVATE-TOKEN |
| analysis.elasticsearch.domain-script-file-name | elasticsearch.ps1 | Authorization: Bearer |
| analysis.dynatrace.domain-script-file-name | dynatrace.ps1 | Authorization: Api-Token |

Przy wyniku `headers` wszystkie sześć połączeń stosuje nagłówki podane przez skrypt. Przy starcie TDW sprawdza nazwy plików. Przy gotowych adresach i plikach wystarczy zapisać PAT GitHub Copilot. Odczyt lub odświeżenie Settings ponownie sprawdza listę, a samo uzyskanie poświadczeń następuje dopiero przy żądaniu integracji. Istniejący lokalny token wybiera tryb ręczny. Wybór oznaczony jako domyślny przywraca dziedziczenie i usuwa lokalne nadpisanie tokena. Ręczne ustawienie Elasticsearch przyjmuje pełną wartość Authorization.

Metoda jest związana z originem base-url z konfiguracji instalacji. Zmiana hosta wymaga odpowiedniej aktualizacji tej konfiguracji. Plik usunięty podczas pracy powoduje błąd przed wysłaniem żądania, również przy ważnych poświadczeniach w cache. Przy kolejnym starcie wybór domyślny jest ustalany z aktualnej zawartości katalogu. Jawny wybór metody jest trwały także po usunięciu pliku. Zasady obowiązują również przy wyłączonym System Assistant.

## SCRIPT

Start TDW uzupełnia katalog system-assistant/domain-scripts w workspace plikami z JAR-a. Operator utrzymuje pliki na dysku. GET /api/system-assistant/auth/scripts zwraca ich nazwy. Zapis i ręczny test sprawdzają Origin i Sec-Fetch-Site. Profil oraz eksport przechowują scriptFileName. Przed każdym użyciem poświadczeń wykonawca czyta bieżący plik. Klucz cache uwzględnia pełny profil, treść pliku i origin docelowego API.

Skrypt jest kodem zaufanego operatora. Windows PowerShell 5.1 wykonuje go bez interakcji pod kontem procesu TDW. Kod trafia na stdin w UTF-8. Limit czasu to 60 s, wspólny limit stdout i stderr to 64 KiB. Windows Job Object pozwala zakończyć także procesy potomne przy zakończeniu wywołania. Sukces wymaga kodu wyjścia 0 i jednego obiektu JSON na stdout zawierającego wyłącznie pola jednego z poniższych formatów.

| Wynik | Pola |
| --- | --- |
| Token | `token` zawiera samą wartość tokenu. Opcjonalne `expiresAt` określa koniec ważności. OpenAPI stosuje Bearer, a integracja stosuje swój nagłówek z tabeli powyżej. |
| Nagłówki | `headers` to niepusta mapa nazw nagłówków HTTP i ich wartości tekstowych. Autor skryptu dobiera nagłówki dla docelowego API, np. `Cookie`, `Authorization`, `X-API-Key` lub nagłówek specyficzny dla danej instalacji. Wymagane `expiresAt` określa, do kiedy TDW może ponownie użyć zestawu. |

`expiresAt` wskazuje przyszłą chwilę ISO 8601 ze strefą. Nazwy muszą być poprawnymi nazwami pól HTTP i unikalne bez względu na wielkość liter. Wartości zawierają drukowalne znaki ASCII, co najmniej jeden znak inny niż spacja i maksymalnie 16 KiB na nagłówek. TDW ustawia dla każdej nazwy jedną wartość ze skryptu. Wartość `Authorization` obejmuje także schemat, jeśli API go wymaga. Nagłówkami transportowymi, takimi jak `Host` i `Content-Length`, zarządza klient HTTP.

Podczas wywołania API skrypt otrzymuje `TDW_AUTH_API_ORIGIN` zawierający schemat, host i port odbiorcy. Skrypt zwraca wyłącznie poświadczenia dla tego odbiorcy. Skrypt obsługujący jedną instalację porównuje ten adres z zaufanym originem aplikacji przed wydaniem poświadczeń. Do `Cookie` dobiera ciasteczka aplikacji właściwe dla obsługiwanego API. TDW stosuje wynik do pojedynczego żądania w skonfigurowanym originie. Transport blokuje przekierowania.

Poświadczenie z datą ważności można wykorzystać ponownie do 15 s przed upływem terminu. Token bez daty lub wynik o krótszej ważności służy jednemu żądaniu. Pamięciowy cache SCRIPT i OAuth2 przechowuje łącznie do 128 definicji, a blokada pobierania dotyczy jednej definicji. Test zapisanego profilu uruchamia skrypt z `TDW_AUTH_API_ORIGIN=local-test`, sprawdza nowy wynik i zwraca jedynie `success` i `expiresAt` z `Cache-Control: no-store`. Wynik testu pozostaje poza cache. Wartości nagłówków ze skryptu i wyjście procesu pozostają poza diagnostyką, konfiguracją, historią i eksportem. SDK i MCP korzystają z tego samego przypisania i wykonawcy OpenAPI. Wycofanie ustawienia wymaga zapisania poprzedniego przypisania Auth lub odpięcia skryptu.

## OIDC

Każdy wpis Auth o typie OIDC ma własne połączenie operatora workspace,
dostępne dla przypisanych API, również przez MCP. Różne ID Auth pozwalają
zalogować różnych użytkowników u tego samego dostawcy. Wspólny wpis Auth
w kilku profilach celowo oznacza wspólne połączenie. Nie jest to model wielu
kont TDW ani logowanie do TDW.

Operator zapisuje konfigurację i wybiera Zaloguj w pełnym ekranie. Backend
odkrywa endpointy z issuer URL, sprawdza zgodność issuer i buduje request
Authorization Code z PKCE S256 i nonce. Przeglądarka przechodzi do dostawcy;
użytkownik podaje tam swoje hasło. Klient musi być zarejestrowany u dostawcy
z dokładnym redirect URI i uprawnieniami docelowego API.

Rozpoczęte logowanie ma jednorazowy state, TTL 5 min i jest powiązane
z losowym cookie `tdw_oidc_browser` (HttpOnly, SameSite=None, zawsze Secure),
zapisanym profilem i dokładnym callback URI. Zmiana konfiguracji, inna
przeglądarka, wygaśnięcie lub ponowny callback blokują wymianę kodu.
Pending logowania są ograniczone do 100. Callback sprawdza podpis JWT,
issuer, audience, ważność, subject i nonce ID tokenu. Do API wysyłany jest
access token, nigdy ID token.

Access/refresh tokeny, podpisany ID token i verifier nie są zapisywane na
dysku. Refresh używa otrzymanego refresh tokenu, zachowując tożsamość
użytkownika. Błąd refresh lub brak możliwości odnowienia wymaga ponownego
logowania. Restart usuwa połączenia i pending logowania. Rozłącz czyści
lokalny stan danego profilu i jego rozpoczęte logowania; nie wykonuje
globalnego wylogowania SSO ani cofnięcia operacji biznesowych.

| Endpoint | Znaczenie |
| --- | --- |
| GET /api/system-assistant/auth/status | Stan połączeń zapisanych profili OIDC, bez tokenów, no-store |
| POST /api/system-assistant/auth/{id}/login | `{returnPath, conversationId?, profileId?}`; zwraca authorizationUrl i cookie; wymaga callbacku w tym samym originie TDW |
| GET /api/system-assistant/auth/callback | Kod/state lub błąd dostawcy; 303 do zwalidowanego returnPath z auth=success albo failed oraz powiązanym localRunId/profileId dla rozmowy; bez tokenów i treści błędu dostawcy |
| POST /api/system-assistant/auth/{id}/disconnect | JSON, usuwa lokalne połączenie |

Endpointy są dostępne tylko po włączeniu System Assistant. Dev proxy
zachowuje oryginalny Host dla `/api/system-assistant/auth`. Reverse proxy
musi przekazać prawidłowy zewnętrzny host/protokół do Springa, aby callback
odpowiadał zarejestrowanemu redirect URI.

## UX i weryfikacja

Zakładka Auth używa formularzy inline i wspólnych kontrolek. Usunięcie
używanego Auth wymaga wcześniejszej zmiany lub odpięcia par API–Auth w profilach. Zmiana typu czyści pola
poprzedniego typu, zachowując nazwę/ID. Zaloguj/Rozłącz korzystają z zapisu,
a niezapisany szkic blokuje te akcje w edytorze Auth. Stan połączenia i
konfiguracja są oddzielne. Ręczny login wraca do Auth.

Przed przyjęciem tury System Assistant wywołuje `OidcLoginPort.authorization`
dla unikalnych OIDC aktywnych operacji wybranego profilu. Ważny token lub
skuteczny refresh dopuszcza turę. Brak tokenu, brak refresh lub nieudany refresh
daje `409 {code: "AUTH_LOGIN_REQUIRED", message, authProfileId}`. Nie zapisuje
wiadomości, nie uruchamia SDK ani biznesowego requestu. Brakujące API i
nieprzypisane Auth nie blokują rozmowy. Nie jest to obsługa błędów auth podczas
już przyjętej tury ani automatyczne ponawianie wywołań.

FE przechwytuje wyłącznie ten kod/status, rozpoczyna login z ID rozmowy,
profilu i wymaganym returnPath, następnie wykonuje location.assign. Ścisła
lista returnPath obejmuje wyłącznie `/system-assistant` i
`/system-assistant/chat`, bez query/hash, zewnętrznych adresów i aliasów.
Trasa embedded wymaga pary conversationId/profileId; ręczny login z Auth
podaje pełną trasę bez ID. Serwer wiąże cel z state/browser i TTL 5 min,
z limitem 100. Parametry callbacku nie nadpisują celu. Odmowa dostawcy także
wraca do powiązanej rozmowy. Przy braku poprawnego browser binding nie ma
powrotu do prywatnej rozmowy ani wymiany kodu; pozostaje ogólny błąd Auth.

localRunId jest odtwarzany w obu widokach. Embedded zamyka picker i pokazuje
kompaktowy chat bez aside; pełny widok zachowuje standardowe aside. Na czas
logowania oba widoki przechowują w sessionStorage odrzuconą wiadomość,
conversationId/profileId/returnPath, model/reasoning i termin ważności (5 min). Ramka dołącza
opcjonalny ostatni zweryfikowany ingress; pełny ekran zapisuje context=null.
Po pasującym powrocie success frontend wysyła odrzuconą wiadomość dokładnie
raz, po gotowości edytora, właściwej idle rozmowy, profilu, konfiguracji,
katalogu AI i PAT, z pierwotnymi preferencjami. Nie pokazuje komunikatu
o odtworzeniu tekstu. Failed lub zablokowane wznowienie pozostawia pole
do ręcznej obsługi. Ponowny AUTH_LOGIN_REQUIRED tej próby nie uruchamia
kolejnego loginu, a nieustalony wynik POST używa wyłącznie reconciliation.
To wznowienie requestu odrzuconego przed akceptacją, bez retry zaakceptowanej
tury ani operacji biznesowej. Tokeny pozostają na backendzie. Rekord jest
ściśle walidowany i konsumowany jednorazowo przy odczycie. Obcy, wygasły,
uszkodzony lub poprzedni kształt jest odrzucany. Filtr profili używa ingress,
nigdy historycznego pageContext rozmowy. Treść wiadomości nie trafia do API
loginu, URL ani state dostawcy. Niedostępny storage blokuje przekierowanie
i zachowuje tekst w edytorze. Błąd rozpoczęcia loginu usuwa cache i zachowuje
tekst. Szkic konfiguracji nie jest przechowywany na czas logowania.

SameSite=None; Secure umożliwia cookie w cross-site iframe przy dopuszczonych
third-party cookies. Wymaga HTTPS (przeglądarki mają wyjątki dla localhost);
pełnej blokady third-party cookies ani zakazu osadzania u providera nie
obchodzimy. Sandbox/CSP i protokół Browser Tools nie są zmieniane, nie ma
popupów ani ponownego handshake tylko w celu wznowienia rozmowy.

Testy: `SystemAssistantAuthConfigurationTest`, `SystemAssistantAuthControllerTest`,
`OpenApiAuthenticationTest`, `OidcLoginTest`, SDK/snapshot i MCP wire,
architektura oraz frontendowe Auth/page/import-export. Kontrolowany dostawca
OIDC weryfikuje także odrzucenia i refresh. Smoke test rzeczywistego Keycloak
wymaga dostawcy i rejestracji klienta operatora.
