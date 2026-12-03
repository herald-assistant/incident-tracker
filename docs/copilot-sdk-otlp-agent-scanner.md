# Telemetria sesji Copilot SDK

## Plik sesji

Telemetria CLI jest domyślnie wyłączona. Ustaw `TDW_COPILOT_OTLP_ENABLED=true` i uruchom TDW ponownie. Przy domyślnych ustawieniach CLI zapisze sygnały do `tdw-data/telemetry/<sessionId>.jsonl`. ID sesji odpowiada atrybutowi `gen_ai.conversation.id`. W System Assistant znajdziesz je również w `continuation.copilotSessionId` w pliku `tdw-data/runs/<localRunId>/run.json`. Wznowienie sesji dopisuje zdarzenia do tego samego pliku. Jednostki równoległe z osobnymi sesjami mają osobne pliki. Klienci administracyjni (katalog modeli, usunięcie sesji) nie tworzą pliku. Jeśli ID wymaga zastępczej nazwy pliku, TDW używa deterministycznego UUID z prefiksem `~`.

Plik powstaje po wyemitowaniu sygnałów przez CLI. Po zakończeniu tury odczytaj spany wywołania modelu. Poniższe polecenie pokazuje instrukcje systemowe, wiadomości, definicje narzędzi i odpowiedź dla **każdego** wywołania, również po użyciu narzędzia.

```powershell
$sessionId = Read-Host 'ID sesji Copilot SDK'
Get-Content -LiteralPath ".\tdw-data\telemetry\$sessionId.jsonl" -Encoding utf8 |
    ForEach-Object { $_ | ConvertFrom-Json } |
    Where-Object { $_.type -eq 'span' -and $_.attributes.'gen_ai.operation.name' -eq 'chat' } |
    ForEach-Object {
        [pscustomobject]@{
            Session = $_.attributes.'gen_ai.conversation.id'
            System = $_.attributes.'gen_ai.system_instructions'
            Messages = $_.attributes.'gen_ai.input.messages'
            Tools = $_.attributes.'gen_ai.tool.definitions'
            Output = $_.attributes.'gen_ai.output.messages'
        } | Format-List
    }
```

Są to pola wyemitowane przez CLI. Kompletność zależy od wersji CLI, providera i rodzaju sygnału. Załącznik przekazany jako SDK blob może być reprezentowany w śladzie metadanymi. Plik zawiera dane rozmowy i użytych API, a katalog `tdw-data` jest pomijany przez Git.

| Zmienna środowiskowa TDW | Domyślnie | Znaczenie |
| --- | --- | --- |
| `TDW_COPILOT_OTLP_ENABLED` | `false` | Włączenie diagnostyki CLI |
| `TDW_COPILOT_OTEL_EXPORTER_TYPE` | `file` | `file` lub `otlp-http` |
| `TDW_COPILOT_OTEL_DIRECTORY` | `${tdw.workspace.directory}/telemetry` | Katalog plików sesji SDK |
| `TDW_COPILOT_OTLP_CAPTURE_CONTENT` | `true` | Zapis treści wiadomości i danych narzędzi udostępnionych przez CLI |
| `TDW_COPILOT_OTLP_ENDPOINT` | `http://127.0.0.1:8081` | Adres bazowy dla eksportera HTTP |
| `TDW_COPILOT_OTLP_SOURCE_NAME` | `team-delivery-workspace` | Nazwa źródła |

W IntelliJ możesz ustawić te zmienne w lokalnej konfiguracji uruchomienia. Aby przejść z aktywnego eksportu plikowego na HTTP, ustaw `TDW_COPILOT_OTEL_EXPORTER_TYPE=otlp-http` w konfiguracji uruchomienia. Aby wyłączyć diagnostykę, ustaw `TDW_COPILOT_OTLP_ENABLED=false`. Zmiany wymagają restartu TDW. Ustawienia dotyczą nowych wywołań i dane zapisane wcześniej pozostają w swoim dotychczasowym miejscu.

## Agent Scanner przez OTLP/HTTP

Wybierz adres bazowy odbiornika, bez końcówki `/v1/traces`. Przy starcie TDW loguje wybrany eksporter, katalog lub adres, nazwę źródła i ustawienie przechwytywania treści. Katalog roboczy CLI jest domyślnie poza repozytorium TDW, aby CLI nie dołączał jego `AGENTS.md` do instrukcji sesji.

## Kontrola odbioru

1. Przed runem odczytaj `Invoke-RestMethod http://127.0.0.1:8081/api/status` i
   zapisz `traces`, `metrics`, `logs`, `lastSignalAt` oraz `paused`.
2. Uruchom kontrolowana analize bez wrazliwych danych. Zanotuj czas startu,
   identyfikator joba i wersje CLI z eventu `platform.copilot_runtime`.
3. Odczytaj status ponownie. Potwierdz nowy czas sygnalu i wzrost `traces`.
   `connected=true` oznacza dowolny historyczny sygnal, nie biezace polaczenie.
   `contentCaptured=true` takze moze pochodzic ze starszych sesji i nie
   dowodzi, ze biezacy run TDW mial wlaczone `capture-content`.
4. Odczytaj `Invoke-RestMethod http://127.0.0.1:8081/api/sessions` i znajdz
   nowy rekord z czasu runu. Dla Incident Analysis `conversationId` Copilota
   ma prefiks `analysis-`; identyfikator sesji nie jest polem publicznego
   snapshotu joba. Jego
   `/api/sessions/{id}` udostepnia spany i raw signals. Sprawdz obecne
   `invoke_agent`, `chat`, model i liczniki usage. Brak atrybutu pozostaje
   brakiem danych; nie zastapuj go zerem ani estymacja.
5. Jesli Scanner odebral trace, ale nie potrafi znormalizowac sesji lub rund,
   porownaj raw keys z fixture Scanner i dodaj tam osobny, zanonimizowany test
   kontraktowy. Nie zmieniaj znaczenia wyemitowanych danych w TDW.
