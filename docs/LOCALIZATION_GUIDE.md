# Inclusave Internationalization (i18n) & XML Language Pack Guide

**Inclusave** (with the built-in **Echo Alert** emergency engine) is designed as a global open-source platform that any country, Deaf association, NGO, or emergency agency can adopt and localize in under 30 minutes — without modifying Kotlin or JavaScript source code.

---

## 1. Two-Layer XML Language Pack Architecture

### Layer A — Standard Android XML Resources (Compile-Time Bundled)
Inclusave ships with standard Android `<resources>` XML packs ready out of the box:
- `android-app/app/src/main/res/values/strings.xml` — **English (`en`)** (Base)
- `android-app/app/src/main/res/values-es/strings.xml` — **Español (`es`)**
- `android-app/app/src/main/res/values-fr/strings.xml` — **Français (`fr`)**
- `android-app/app/src/main/res/values-pt/strings.xml` — **Português (`pt`)**

### Layer B — Runtime Drop-In XML Language Packs (`LanguagePackManager.kt`)
For territories whose language is not yet bundled (e.g., Dutch `nl`, Haitian Creole `ht`, Papiamento `pap`, Swahili `sw`, Arabic `ar`, Hindi `hi`, Japanese `ja`):
1. Copy `docs/i18n/inclusave_language_pack_template.xml` and translate the text inside each `<string name="...">...</string>` tag.
2. Keep format placeholders (`%1$s`, `%2$s`) intact — Inclusave automatically injects the active territory's **Sign Language code** (e.g., `TTSL`, `JSL`, `ASL`, `BSL`, `LSM`, `LSF`, `LIBRAS`, `NGT`, `SASL`, `ISL`, `Auslan`) and **Emergency Relay number** (`999`, `911`, `112`, `190`, `114`, `000`).
3. Host the XML file on your Mission Control CMS (or any HTTPS URL) and load it directly in **Settings → Territory, Flag & Language Pack → Load XML URL** — zero app rebuild required!

---

## 2. Built-In Territory & Flag Registry (34 Exportable Territories)

| Region | Included Territories, Flags & Native Sign Language Paradigms |
|---|---|
| **Caribbean (17)** | 🇹🇹 Trinidad & Tobago (`TTSL`, 999) · 🇯🇲 Jamaica (`JSL`, 119) · 🇧🇧 Barbados (`BSL/ASL`, 211) · 🇬🇾 Guyana (`ASL`, 911) · 🇧🇸 Bahamas (`ASL`, 919) · 🇱🇨 Saint Lucia (`SLSL`, 999) · 🇬🇩 Grenada (`ASL`, 911) · 🇻🇨 St. Vincent (`ASL`, 999) · 🇦🇬 Antigua & Barbuda (`ASL`, 911) · 🇩🇲 Dominica (`ASL`, 999) · 🇰🇳 St. Kitts & Nevis (`ASL`, 911) · 🇧🇿 Belize (`ASL`, 911) · 🇭🇹 Haiti (`LSH`, 114) · 🇩🇴 Dominican Rep. (`LSRD`, 911) · 🇨🇺 Cuba (`LSC`, 106) · 🇵🇷 Puerto Rico (`PRSL`, 911) · 🇸🇷 Suriname (`NGT`, 115) |
| **Americas (6)** | 🇺🇸 USA (`ASL`, 911) · 🇨🇦 Canada (`ASL/LSQ`, 911) · 🇲🇽 Mexico (`LSM`, 911) · 🇧🇷 Brazil (`LIBRAS`, 190) · 🇨🇴 Colombia (`LSC`, 123) · 🇻🇪 Venezuela (`LSV`, 911) |
| **Europe (5)** | 🇬🇧 UK (`BSL`, 999) · 🇪🇸 Spain (`LSE`, 112) · 🇫🇷 France (`LSF`, 114) · 🇳🇱 Netherlands (`NGT`, 112) · 🇩🇪 Germany (`DGS`, 112) |
| **Africa & Asia-Pacific (6)** | 🇳🇬 Nigeria (`NSL`, 112) · 🇰🇪 Kenya (`KSL`, 999) · 🇿🇦 South Africa (`SASL`, 112) · 🇮🇳 India (`ISL`, 112) · 🇦🇺 Australia (`Auslan`, 000) · 🇯🇵 Japan (`JSL`, 110) |

---

## 3. Contributing a New Territory or Language Pack
1. Copy `docs/i18n/inclusave_language_pack_template.xml` to `android-app/app/src/main/res/values-<iso-code>/strings.xml`.
2. Add your `TerritoryProfile(...)` entry in `LanguagePackManager.kt` if not already listed.
3. Open a pull request — all existing strings fall back safely to English if a key is omitted.
