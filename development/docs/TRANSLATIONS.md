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

`about_privacy_text`, `settings_usage_stats_desc`, `settings_feedback`, `settings_feedback_desc`, `feedback_title`,
`feedback_rating`, `feedback_idea`, `feedback_problem`, `feedback_message`, `feedback_message_optional`,
`feedback_hint`, `feedback_thanks`, `feedback_failed`, `feedback_send`, `feedback_stars` (plural)
