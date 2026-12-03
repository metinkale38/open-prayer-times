# open-prayer-times

open-prayer-times is the core library powering the Prayer Times Android App
(https://github.com/metinkale38/prayer-times-android). It provides a Kotlin/JVM
implementation for retrieving Islamic prayer times, from both online sources and
local calculations.

The project is split into Gradle modules so the calculation, client, and server
logic can be reused independently. The current build targets the JVM; the module
boundaries are intended to allow additional targets later, but Kotlin
Multiplatform is not enabled yet.

`calctimes` is licensed under LGPL-3.0; all other modules are licensed under
Apache-2.0.

## Project Modules

### calctimes - Local Calculation Engine

Offline prayer time calculations based on a Kotlin port of
[PrayTimes.org](http://praytimes.org/).

- No internet connection required
- Multiple calculation methods: MWL, ISNA, Egypt, Makkah, Karachi, UOIF,
  Russia, Malaysia, Singapore, Tehran, Jafari
- Configurable high-latitude adjustments and midnight modes
- Uses latitude, longitude, elevation, timezone, and date

```kotlin
import dev.metinkale.calctimes.CalcTimes
import dev.metinkale.calctimes.Method
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

val calc = CalcTimes(
    52.52,
    13.405,
    34.0,
    TimeZone.of("Europe/Berlin"),
    Method.MWL
)
val times = calc.getPrayerTimes(LocalDate(2022, 11, 16))

val fajr = times.fajr
val sunrise = times.sunrise
val dhuhr = times.dhuhr
val asr = times.asrShafi
val maghrib = times.maghrib
val ishaa = times.ishaa
```

#### Provenance and License

`calctimes` is a Kotlin port of **PrayTimes.js 2.3**.

The upstream library carries this header:

```text
PrayTimes.js: Prayer Times Calculator (ver 2.3)
Copyright (C) 2007-2011 PrayTimes.org
Developer: Hamid Zarrabi-Zadeh
License: GNU LGPL v3.0
```

PrayTimes.js 2.3 is licensed under **GNU LGPL v3.0**. As a derivative work,
`calctimes` is licensed under LGPL-3.0. Redistributions must retain the
copyright notice, credit PrayTimes.org, link back to the original project, and
comply with the LGPL (including source availability for modifications). It
cannot be relicensed as MIT or Apache-2.0 only.

The full license text is in `calctimes/LICENSE`, with the incorporated GPL-3.0
terms in `calctimes/LICENSE.GPL-3.0`. Upstream attribution is in
`calctimes/NOTICE.txt`.

#### Differences from PrayTimes.js 2.3

The astronomy core is based on 2.3. The API and behavior differ in these areas:

- Kotlin/JVM API returning typed `LocalTime` values instead of formatted strings.
- Returns both Asr variants, Zawal, and the first/last thirds of the night.
- Adds high-latitude modes `OneThird`/`OneFifth` and `HighLatsType.Max`/`Strict`.
- Adds the method presets `UOIF`, `Russia`, `Malaysia`, and `Singapore`.
- Uses `Midnight.SunsetFajr` as the default and for every bundled method.
- Exposes per-prayer offsets, angle overrides, and an elevation toggle.
- Defaults differ: bundled presets use no high-latitude adjustment and Imsak =
  Fajr, while 2.3 defaults to `NightMiddle` and Imsak 10 minutes before Fajr.

### client - API Client

JVM client for the hosted open-prayer-times API. The default base URL is
`https://opt.mk38.de` and can be changed at runtime:

```kotlin
import dev.metinkale.openprayertimes.OpenPrayerTimes

OpenPrayerTimes.configure("https://prayer.example.org/api")

val cities = OpenPrayerTimes.search("Berlin")
val times = OpenPrayerTimes.fetch(cities.first().provider, cities.first().id)
```

Only `http://` and `https://` URLs are accepted. The URL may include a path
prefix; a single trailing slash is removed. Invalid or empty URLs are rejected
with `IllegalArgumentException`.

### server - REST API (Ktor)

Ktor server exposing cities, prayer times, Hijri dates, and events. Prayer times
from external providers are cached in PostgreSQL.

Supported providers:

- Diyanet - Presidency of Religious Affairs, Turkey
- IGMG - Islamische Gemeinschaft Milli Gorus, Germany
- London - Unified Islamic Prayer Timetable (londonprayertimes.com)
- NVC - NamazVakti.com
- Semerkand - Semerkand Takvimi (semerkandtakvimi.com)
- Vaktija.eu - Vaktija.eu (vaktija.eu)
- Vaktija.ba - Vaktija.ba (vaktija.ba)
- Calc - Local calculation from GeoNames coordinates using `calctimes`

### hijri - Hijri Date Conversion

Converts between Gregorian and Hijri dates using Diyanet mappings and provides
Hijri month events.

```kotlin
import dev.metinkale.openprayertimes.hijri.toHijriDate
import kotlinx.datetime.LocalDate

val hijri = LocalDate(2022, 11, 16).toHijriDate()
```

By default the Diyanet mapping is used with a day offset of `0`. The calculation
and offset can be configured globally:

```kotlin
import dev.metinkale.openprayertimes.hijri.HijriCalculation
import dev.metinkale.openprayertimes.hijri.HijriConfiguration
import dev.metinkale.openprayertimes.hijri.HijriConfig

HijriConfig.current = HijriConfiguration(HijriCalculation.UmmulQura, dayOffset = 1)
// ...
HijriConfig.current = HijriConfiguration()
```

### diyanet-client - Diyanet API Client

Low-level client for the Diyanet Awqat Salah API. It handles login, JWT access
tokens, token refresh, place lookup, and daily/monthly/yearly prayer times. It is
used by the server and is not required for local calculations.

## Requirements

- JDK 17 or newer (the Gradle wrapper is included)
- PostgreSQL for the server
- Network access for external provider requests and dependency resolution

## Build and Test

```bash
./gradlew build
./gradlew test
```

Individual modules can be built or tested with their Gradle path, for example:

```bash
./gradlew :calctimes:test
./gradlew :server:build
```

## Published Packages

The first release starts at `1.0.0`. Every following push to `main` creates a
semantic version tag (`vMAJOR.MINOR.PATCH`) and publishes the library modules to
GitHub Packages:

| Module      | Maven coordinates              |
|-------------|--------------------------------|
| `calctimes` | `dev.metinkale:calctimes`      |
| `client`    | `dev.metinkale:client`         |
| `hijri`     | `dev.metinkale:hijri`          |

The version is derived from conventional commit messages:

- `feat:` -> minor version
- `fix:` and other commits -> patch version
- `feat!:` or a `BREAKING CHANGE:` footer -> major version

Local builds use `1.0.0-SNAPSHOT` by default. Use `-PreleaseVersion=1.2.3`
to build or publish a specific version locally.

GitHub Packages requires authentication even for public packages. Create a
personal access token with the `read:packages` scope and use it as the password.

### Gradle

```kotlin
repositories {
    maven {
        url = uri("https://maven.pkg.github.com/metinkale38/open-prayer-times")
        credentials {
            username = System.getenv("GITHUB_ACTOR")
            password = System.getenv("GITHUB_TOKEN")
        }
    }
}

dependencies {
    implementation("dev.metinkale:calctimes:1.0.0")
    implementation("dev.metinkale:client:1.0.0")
    implementation("dev.metinkale:hijri:1.0.0")
}
```

### Maven

Add the repository and credentials to your `pom.xml` / `settings.xml`:

```xml
<repositories>
    <repository>
        <id>github</id>
        <url>https://maven.pkg.github.com/metinkale38/open-prayer-times</url>
    </repository>
</repositories>
```

```xml
<servers>
    <server>
        <id>github</id>
        <username>YOUR_GITHUB_USERNAME</username>
        <password>${env.GITHUB_TOKEN}</password>
    </server>
</servers>
```

```xml
<dependency>
    <groupId>dev.metinkale</groupId>
    <artifactId>calctimes</artifactId>
    <version>1.0.0</version>
</dependency>
```

### Docker Image

The server image is published to GitHub Container Registry for every release:

```bash
docker pull ghcr.io/metinkale38/open-prayer-times/server:latest

docker run --rm -p 8080:8080 \
  -e JDBC_URL="jdbc:postgresql://host:5432/openprayertimes" \
  -e JDBC_USERNAME="openprayertimes" \
  -e JDBC_PASSWORD="secret" \
  ghcr.io/metinkale38/open-prayer-times/server:latest
```

Available tags are `latest`, `MAJOR.MINOR.PATCH`, `MAJOR.MINOR`, `MAJOR`, and
`sha-<commit>`. Packages are private by default. Either authenticate with
`docker login ghcr.io` using a token with `read:packages`, or make the package
public in the repository's package settings.

## Run the Server

The server reads its database configuration from environment variables:

```bash
export JDBC_URL="jdbc:postgresql://localhost:5432/openprayertimes"
export JDBC_USERNAME="openprayertimes"
export JDBC_PASSWORD="secret"
export DB_POOL_SIZE="5" # optional

./gradlew :server:run
```

It listens on `0.0.0.0:8080`. The server expects an existing PostgreSQL schema
with the provider/city tables, the `times` cache table, the `geonames` table, and
the `join_names` database function. Schema migrations are not included in this
repository. The Vaktija provider tables and their location data can be created with
`sql/vaktija-eu.sql` and `sql/vaktija-ba.sql`. Vaktija.ba coordinates are derived
from OpenStreetMap via Photon (ODbL 1.0).

### Self-hosting

To use your own deployment, start the `server/` module and configure the client
with its public URL:

```kotlin
OpenPrayerTimes.configure("https://prayer.example.org")
```

The default remains `https://opt.mk38.de`.

## REST API

Common routes:

```text
GET /search?q=Berlin
GET /search?lat=52.52&lng=13.405
GET /                                      # list providers
GET /{provider}/...                        # list cities or resolve a city
GET /{provider}/{city}/today
GET /{provider}/{city}/json                # remaining days of the current year
GET /{provider}/{city}/csv
GET /{provider}/{city}/{yyyy-mm-dd}
GET /date
GET /date/{yyyy-mm-dd}
GET /date/{year}                           # Hijri events in a Gregorian year
GET /hijri/{yyyy-mm-dd}
GET /hijri/{year}                          # Hijri events in a Hijri year
```

## License

This repository uses two licenses:

- `calctimes/`: GNU Lesser General Public License v3.0. See
  `calctimes/LICENSE`, `calctimes/LICENSE.GPL-3.0`, and `calctimes/NOTICE.txt`.
- All other modules and files: Apache License 2.0. See the root `LICENSE`.
