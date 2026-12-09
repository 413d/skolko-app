## Summary

<!-- What does this change do and why? -->

## Checklist

- [ ] Built and tested locally (`cd apps/android && ./gradlew :app:assembleDebug :app:assembleRelease :app:lintDebug :app:testDebugUnitTest :baselineprofile:assemble`)
- [ ] Exact decimal math preserved (`BigDecimal`, no `Double`/`Float` for money or rates)
- [ ] Cold-start speed & offline-first invariants preserved (no main-thread I/O on startup, no hardcoded URLs)
- [ ] No new dependencies added without prior discussion / justification
