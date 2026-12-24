# Standalone HTML export (Phase 6)

The Android app offers an optional offline browser copy through
`app/src/main/assets/quiz-export-template.html`. It is an export-only derivative of
`Quiz_qb_master_fixed.html`; the reference file itself is unchanged.

## Derivative changes
- Removed Telegram bot-text conversion, JavaScript input evaluation, and the browser
  bank manager/import screens.
- Kept browser learning flow, timed blind exam, review, pass handling, flags,
  crossed-out options, personal notes, and print styles.
- Added a dedicated inert JSON block (`<script type="application/json" id="quiz-embed">`)
  instead of executable embedded state. The exporter escapes `<`, `>`, `&`, U+2028 and
  U+2029 so user text can never terminate the block or inject markup.
- Each exported file gets a unique browser storage key, so an earlier browser run cannot
  override a newly generated file's initial snapshot. Browser changes are independent and
  never sync back to Android.
- No external scripts, fonts, or network dependencies.

## Modes
- Questions only: current bank and pass count, no answers, flags, notes, eliminations,
  drafts or results.
- Review copy: compatible pass entries, flags, notes, eliminations, preferences and last
  question. Native active drafts and native attempt results are only preserved in a full
  native backup. Review copies contain personal notes; the app warns before exporting.

## Verification status
- JVM tests: `StandaloneHtmlExportTest` covers both modes, single-profile isolation,
  unique storage keys, and literal handling of markup-like text.
- Browser verification on a real Android/desktop browser was **not performed** in this
  environment. Browser file access and localStorage behavior vary by browser.
