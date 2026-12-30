# Account tables · five follow-ups from PR #91

Minh checked this part of [#203](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/203) on 29 December 2026 at `dev` revision `b09f0b31`. The full backend pass on [fresh Docker data](full-stack.md) is still due after #152 and #154 reach `dev`.

## What the database protects

1. **Delete dependent rows first.** [Dictionary §4](../diagram/m2_diagram/ERD%20docs/CP-data-dictionary.md#g-identity) records the absence of cascading deletes. The [account migration](../../backend/src/main/resources/db/migration/core/V202612171612__account_identity.sql) leaves foreign keys at the default `NO ACTION`. The [pending registration cleanup](../../backend/src/main/java/com/roomscanner/cp/account/repository/PendingRegistrations.java) locks and rechecks an expired local registration. It excludes accounts with a Google identity or refresh token, then deletes activation tokens, the customer and finally the account. An outstanding reference can still prevent deletion.
2. **Rotate in one transaction.** [AuthService](../../backend/src/main/java/com/roomscanner/cp/account/service/AuthService.java) locks the owner, reads the token again, revokes the current token, inserts its successor, then links the old row to it. The [column comment](../../backend/src/main/resources/db/migration/core/V202612252232__account_check_names.sql) records this order. Inserting first would leave two unrevoked rows in one family and trigger `23505`. The migration test `rotationKeepsOneUnrevokedTokenPerSessionAndAllowsAnotherDevice` verifies the write sequence and rejects an extra unrevoked token in the same family. [AuthFlowTest](../../backend/src/test/java/com/roomscanner/cp/account/AuthFlowTest.java) covers rollback during rotation and concurrent refreshes.
3. **Reject the five invalid writes.** [AccountMigrationTest](../../backend/src/test/java/com/roomscanner/cp/account/repository/AccountMigrationTest.java) exercises each case below against PostgreSQL.
4. **Match the refresh-token dictionary to the migration.** Section 4 lists expiry after issue, a 32-byte digest and a replacement link only on a revoked row pointing to a different token. The foreign key preserves the owner, family and expiry. A successor can be claimed once. The unique index `uq_refresh_token_live_family` counts rows with `revoked_at IS NULL`, including expired rows. The service checks expiry separately.
5. **Identify the failing rule.** The [follow-up migration](../../backend/src/main/resources/db/migration/core/V202612252232__account_check_names.sql) gives the checks stable names while preserving the original Flyway migration. The test helper `rejectCheck` asserts SQLSTATE `23514` and the constraint name. HTTP response codes require separate API tests.

| Invalid write | Test in AccountMigrationTest | Expected database result |
|---|---|---|
| Link an unrevoked token to a successor | `aLiveTokenCannotPointToASuccessor` | 23514 · `ck_refresh_token_rotation` |
| Point a revoked token to itself | `aTokenCannotReplaceItselfEvenAfterRevocation` | 23514 · `ck_refresh_token_rotation` |
| Add a second identity with a different subject to one account | `onlyOneIdentityPerAccountEvenForDistinctSubjects` | 23505 · uniqueness |
| Link an unsupported identity provider | `ssoRequiresGoogle` | 23514 · `ck_sso_identity_google` |
| Insert a 31-byte refresh digest | `refreshDigestMustBeExactly32Bytes` | 23514 · `ck_refresh_token_digest` |

## Repeat the focused check

Use JDK 25 with Docker available for Testcontainers. From `backend/` on Windows, run the following command. On macOS or Linux replace `.\mvnw.cmd` with `./mvnw`. Omit `-o` if dependencies are not cached.

```powershell
.\mvnw.cmd -o "-Dtest=AccountMigrationTest,AuthFlowTest,GoogleFlowTest,GoogleTokensTest" test
```

On 29 December, the four suites passed 31, 44, 14 and 3 tests respectively. **92 passed, 0 failed, 0 errors, 0 skipped.** Google tests use controlled fixtures. See [#128](https://github.com/SAD-2026C-Squad-6/RoomScannerCustomerPortal/issues/128#issuecomment-8156962837) for the separate browser run.

For the rest of #203, record each flow and its invalid-input case on the card. Verify recovery after each outage on the merged setup before claiming Deployment evidence.
