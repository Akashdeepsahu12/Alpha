# Phase 58: Adaptive Responsive Typography System (`TYP-06` / `ADP-01`)

> **Archive · reviewed 2026-12-28.** Adaptive typography and contrast now have JVM tests. Check large text and clipping separately on Android. See [current plan](../../../Documentation/PLAN.md) and [open tasks](../../../Documentation/TASKS.md).

## Execution Tasks
1. [ ] Implement `getAdaptiveTypography`, `getAdaptiveHeroMetric`, and `rememberAdaptiveTypography` in `Type.kt`.
2. [ ] Expose `LocalHeroMetricDisplay` and `MaterialTheme.heroMetricDisplay`.
3. [ ] Update `CoupleFitTheme` in `Theme.kt` to bind adaptive typography.
4. [ ] Author unit test suite `AdaptiveTypographyTest.kt`.
5. [ ] Execute deterministic test verification (`testDebugUnitTest`, `compileDebugAndroidTestKotlin`).
6. [ ] Capture live verification on device via ARTEMIS.
7. [ ] Update documentation, commit, and tag release.
