# DEVDECK third-party notices

Resumed Phase11 source uses refreshed evidence at `audit/phase11/resume/dependencies`:549 resolved components/229 retained license texts after Jackson2.21.7/Tomcat10.1.59/Log4j2.25.5. Older candidate artifacts retain their original notices/bytes. The missing Mono.Posix exact metadata and MPL/LGPL/native/source obligations below remain unresolved; regeneration is not legal clearance. Owner project license remains pending.

Candidate: 1.10.0-rc.1. This document does not grant a license to DEVDECK's own source. The owner has not selected a project license. Public distribution is blocked pending docs/RELEASE_READINESS.md. Phase11 preserves exact upstream notices and existing dependency evidence; no new third-party runtime is redistributed or legal clearance implied. Mono.Posix/native and corresponding-source obligations below remain open. MIT (permissive attribution) and Apache-2.0 (additional patent/NOTICE provisions) are options for owner review, not applied licenses; dependency compatibility and contributor rights still need review. A public repository alone does not grant broad reuse rights: [GitHub's license guidance](https://choosealicense.com/no-permission/). This inventory is not a definitive legal opinion.

Resolved package versions, origins, declarations and retained upstream copyright/license texts are in `notices/inventory.json`, `notices/sbom.cdx.json`, `notices/licenses/` and `notices/upstream/` in the Windows candidate. The source locations are `audit/phase10/dependencies/`. Android bundles the same evidence under `assets/public/notices/`. These inventories include build/test tools as well as runtime libraries; inclusion in the inventory does not mean a tool is bundled. Content-addressed filenames are mapped to components by inventory.json.

| Component family | License evidence / obligation |
| --- | --- |
| Spring Boot / Spring Framework / Spring Security / Tomcat / Jackson / Springdoc | Resolved Maven POMs and JAR LICENSE/NOTICE entries; mostly Apache-2.0, with individual transitive terms retained in the inventory. Preserve copyright, license and NOTICE files. |
| OSHI | MIT, as declared by the resolved POM and upstream source: https://github.com/oshi/oshi |
| JNA | Apache-2.0 OR LGPL-2.1-or-later. Keep the actual JAR notices and review embedded native notices: https://github.com/java-native-access/jna#license |
| React / React DOM / React Router / TanStack Query / Zustand / dnd-kit | Installed pinned npm package licenses, primarily MIT. Preserve package-specific copyright notices; inventory includes transitive modules. |
| Tailwind CSS / Vite / TypeScript / test/build tooling | Exact installed npm declarations and license texts, including tool-only dependencies. These development tools are not required at runtime. |
| Lucide | ISC with retained Feather MIT attribution. See the exact lucide-react LICENSE in the content-addressed collection. |
| Capacitor core / Android / app plugin | MIT, exact pinned package licenses. https://github.com/ionic-team/capacitor/blob/main/LICENSE |
| AndroidX / Kotlin / OkHttp / ZXing / Cordova | Exact-version Google Maven/Maven Central POMs, upstream licenses and JAR/AAR notices. Common Apache-2.0 and MIT terms must be preserved individually. |
| NAudio.Wasapi / NAudio.Core 2.2.1 | MIT. https://github.com/naudio/NAudio; preserve the package copyright and license. |
| QRCoder 1.7.0 / System.Management and other NuGet dependencies | Exact NuGet declarations, nupkg license files and repository metadata in the inventory; inspect each component. |
| LibreHardwareMonitorLib 0.9.6 | MPL-2.0, repository commit `3d331e3370efb858411f19511373eff65a218701`. Source: https://github.com/LibreHardwareMonitor/LibreHardwareMonitor/tree/3d331e3370efb858411f19511373eff65a218701 . Executable recipients must be informed how to obtain the corresponding covered source under MPL; changes to covered files remain subject to MPL. No upstream LHM source was modified. Preserve its THIRD-PARTY-NOTICES, including embedded PawnIO.Modules LGPL-2.1 terms. Additional embedded-native/source/relinking compliance review remains a release gate. |
| BlackSharp.Core 1.0.7 / DiskInfoToolkit 1.1.2 / RAMSPDToolkit-NDD 1.4.2 | MPL-2.0. Exact repository commits and source URLs are in inventory.json. Retained pinned upstream licenses are in upstream/. Make the corresponding covered source available and preserve notices. These are dependencies of the monitoring library, not permission to install drivers or elevate DEVDECK. |
| HidSharp 2.6.4 | Package-supplied LICENSE.txt retained verbatim. Do not replace it with a guessed SPDX identifier. |
| Mono.Posix.NETStandard 1.0.0 | Legacy package declares a redirecting license URL without an SPDX expression or bundled license text. Exact release/native terms are NOT cleared by this inventory. Resolve or remove through a validated dependency change before public distribution. |

The build uses framework-dependent .NET publishing. Java, .NET runtimes, PowerShell, Android SDK/ADB Platform Tools, USB drivers, Inno Setup and G-Helper are **not bundled**. Obtain them from their official providers under their own terms. No redistribution permission for an external Java vendor or Android SDK package is assumed. Optional G-Helper hotkey interoperability does not redistribute G-Helper.

Windows system fonts are referenced by family and are not copied into the package. Lucide icons retain their license; DEVDECK's simple application icon/splash artwork is repository artwork. No third-party stock photographs or downloadable fonts are bundled.

A project license requires explicit owner approval. MIT is simpler and permissive; Apache-2.0 adds an express patent grant and notice requirements. Neither overrides third-party MPL/LGPL obligations. No LICENSE file has been created or applied by Phase 10.

The candidate installer is generated with unmodified Inno Setup 7.1.1. Its runtime copyright/site notices must remain intact; upstream/inno-setup-license.txt preserves the compiler package license. The compiler itself is not bundled. Review the owner's intended use and current official terms at https://jrsoftware.org/ before public distribution.

The Windows DEVDECK matrix icon is original project vector geometry (audit/phase11/ui-preview/BrandAsset.cs), not a third-party asset. Windows Segoe UI/Consolas are referenced as installed system fonts, not redistributed. Project license selection remains owner-pending.
