# Pending translations

New strings are added in English only (`ui/src/main/res/values/strings.xml`). Android shows the English text in
every other language until a translation lands. Each key below still needs all 22 locale folders.

## Prompt for a translation agent

> You are translating the RideLink Android app (`ui/src/main/res/`). For every key listed under "Keys" in
> `development/docs/TRANSLATIONS.md`, read its English text in `values/strings.xml` and add a translated
> `<string name="…">` to each of these files, before `</resources>`:
> `values-as values-b+brx values-b+doi values-b+kok values-b+mai values-b+mni values-bn values-b+sat values-gu
> values-hi values-kn values-ks values-ml values-mr values-ne values-or values-pa values-sa values-sd values-ta
> values-te values-ur` (each `…/strings.xml`).
> Rules: keep placeholders (`%1$s`, `%1$d`, `%2$d`, `%%`) exactly; escape `'` as `\'`; keep product and model names
> (Ntorq, Raider, Ronin, Apache, Jupiter, Zest, iQube, SmartXonnect, TFT, LCD, codes like U716) in Latin script;
> match the tone of the existing strings in the same file; skip a key a file already has. Then delete the key
> from the list below, run `./gradlew :ui:compileDebugKotlin` and commit as
> `i18n(Strings) : Translate <what>` with no co-author line.

## Keys
- Raider (phase 2): `model_raider`, `ride_gear`
- Apache and Ronin (phase 3): `model_apache_rr310`, `model_apache_rtr310`, `model_apache_u449`, `model_apache_u469`, `model_apache_u796`, `model_apache_u797`, `model_apache_n597`, `model_ronin`, `ride_mode`, `ride_lean`, `race_lap`
- Jupiter and Zest (phase 4): `model_jupiter_u279`, `model_jupiter_u566`, `model_jupiter_u745`, `model_zest`, `model_jupiter_u408`, `model_jupiter_u532`, `settings_find_me`
- iQube (phase 5): `model_iqube_u347`, `model_iqube_u829`, `model_iqube_u546`, `model_iqube_u467`, `model_iqube_u467_plus`, `ride_ev_battery`, `ride_trip_a`, `ride_trip_b`
- Auto mode hint (#22): `model_auto_xor_hint`
- Website (`docs/i18n.js`, English block is the source; other languages fall back to it): `scooters.subtitle`, `scooters.row5.*`, `scooters.row6.*` … `scooters.row9.*`
- Classic Bluetooth Ntorq (#35): `model_ntorq_spp`
- Backup conflict notification (#65): `channel_backup`, `notify_backup_conflict_title`, `notify_backup_conflict_body`
