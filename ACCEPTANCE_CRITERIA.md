# Release evidence
Each milestone requires its own demonstration below, passing earlier applicable cases, a reviewed diff and an updated handoff. Record pass, fail or unverified separately. Treat missing critical runtime checks as open work.
1. Keyboard-only player can open, search, preview, act and return without losing the previous screen or leaking input.
2. All six journeys in PRODUCT.md work from real data. Missing permissions and unsupported interfaces produce specific reasons.
3. No cross-server historical leak, silent destructive action, item loss in tested scenarios or crash from absent optional mods.
4. Offline use works after installation. No unsolicited requests, external assets or analytics.
5. Native, Carbon and Frost pass small-window and high-scale checks. Reduced motion and keyboard-only navigation work.
6. Compare measured results with testing/PLAN.md. Document misses and owner decisions explicitly.
7. Test a clean installed release artifact, migration from the preceding version and recovery from invalid configuration. Preserve existing license. Document known issues and optional compatibility.
