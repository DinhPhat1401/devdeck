# Phase 10 audit evidence

The baseline Phase9.2 source checkpoint is `da74c37`. Phase10 remains uncommitted and is not approved for public distribution. Read docs/PHASE10_REPORT.md and docs/RELEASE_READINESS.md for current results; this folder is sanitized evidence, never a runtime profile.

## Reachable history review

`scripts/tests/history-review.mjs` inspected eight reachable local commits and 556 blobs. No private-key/credential/sensitive-file pattern match was found by that limited scanner. This is not proof of absence and does not inspect inaccessible remote/deleted objects.

One privacy finding: `audit/phase9/README.md` contained a personal user-directory example, introduced in commit `b9487d76cef35c43a0340110791be5c0d8309c12` (blob identifier in evidence/history-review.json). Current text uses a placeholder. The historical path value is not repeated. No confirmed live credential exposure was identified by this check, so no fabricated rotation claim is made. If further review discovers a credential, revoke/rotate it independently of history cleanup.

Owner approval is required before any history rewrite. A possible procedure is: back up repository refs privately, identify exact affected blobs/paths, prepare a reviewed git-filter-repo replacement in a disposable clone, verify every ref and rescan, coordinate all collaborators/remote caches, then obtain explicit approval for any rewritten remote update. Removing current text does not remove old exposure. No rewrite/force-push was performed.

## Dependency evidence

dependencies/inventory.json and sbom.cdx.json contain resolved package metadata. licenses/ retains original package notices; metadata/ stores exact official Maven POMs; upstream/ stores pinned corresponding licenses and source origins. Inventory includes build/test and resolved non-Windows components; it is not an assertion they are bundled. Legacy Mono.Posix license identification and embedded native/source obligations remain release gates. No project license is selected.

Private fixture logs/identities remain in ignored .tools profiles. Only allowlisted counts/statuses/hashes are copied to tracked evidence. No phone serial, private endpoint, credential, key or raw provisioning is included.
