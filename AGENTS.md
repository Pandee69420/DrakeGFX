# DrakeGFX

Build incrementally in the existing Kotlin, Jetpack Compose, Material 3 and Gradle app. Keep file logic modular, testable and independent of UI. Use Room when catalogue, favorites and preset relationships warrant it.

## Workflow

- Inspect the project and run Git status before edits. Preserve user changes. Never use destructive Git commands without explicit permission. Wait for user confirmation after testing before committing.
- Maintain DEVELOPMENT.md with progress, architecture, verification and open issues. Build with the Gradle wrapper after significant changes and resolve compilation errors before declaring completion.
- Ask for essential missing information. Do not invent package layouts, compatibility, endpoints or permissions. Keep local sample archives and signing secrets out of Git and APKs.

## Scope and safeguards

- Milestone one covers sample inspection, Shizuku installation, binder and permission states, persistent offline ZIP imports, validation, extraction, conflict checks, backup, recovery, restoration and a functional dark test UI.
- Default to the private sandbox. For explicitly confirmed, permitted game operations use Shizuku and only the selected installed India (com.mobiin.gp) or Global (com.mobile.legends) edition. Target existing Android/data/<package>/files/dragon2017/assets on the primary emulated volume. Never bypass integrity or anti-cheat protections.
- Scan ZIPs for Art, Audio, AstcInPack and UI roots under variable wrappers. Preserve nested paths. Never take the destination package from a ZIP. Share saved ZIPs but keep applied state, originals and recovery journals separate per target. Verify changes in temporary directories before live testing.
- Validate untrusted archives and sizes, preserve asset paths, preflight overlaps, back up originals before replacement and guard against partial operations. Report progress and per-file results. Support individual and full restore without deleting unrelated files.
- Later milestones cover Home, searchable hero and skin catalogue with previews and state, Favorites, Downloads and Settings, responsive portrait, landscape and tablet layouts and animation. Prioritize persistent favorites, saved presets and one-button compatible bulk apply with conflict detection and results.
- Keep packages in persistent storage with usage and deletion controls. Reuse valid downloads offline. Only fetch missing archives from a configured authorized source with progress. Keep browser-only links separate from direct downloads. Key multiple sources by hero, starting skin and target skin. Persist one favorite pairing per hero independently of the Library.
