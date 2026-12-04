# SCRUM-17 registration and login validation

Applies to POST /api/auth/register and POST /api/auth/login; response shapes remain unchanged.

- Email: trim leading/trailing spaces, lowercase with Locale.ROOT, validate format and a 255-character maximum. Registration and login query lower(trim(email)) to support old mixed-case records. Canonically duplicate registrations return 409. If multiple old records match, login returns 401 rather than choosing an account. Existing rows are not migrated.
- Registration password: remove leading/trailing whitespace before validation and hashing; require at least 6 Unicode code points, reject any remaining whitespace, and limit to 72 UTF-8 bytes for the existing BCrypt encoder. No uppercase, digit or symbol requirement.
- Login password: use identical whitespace normalization and rejection, plus the same byte maximum. Do not enforce the new minimum at login, so existing short passwords remain usable.
- Existing password hashes are not rewritten. Old passwords containing whitespace will not authenticate under the new rule and need a password reset; no reset workflow is added here.
- Display name: optional, trim edges, blank becomes null, maximum 100 UTF-16 code units; repeated names are allowed.
- Invalid fields return 400 using the existing API error envelope. Duplicate email returns 409; incorrect credentials return 401.

## Validation

Frontend build, lint and all 26 tests passed. Seven backend integration tests were added to RegistrationRulesIntegrationTest, but could not run in the authoring environment because the Gradle distribution could not be downloaded. Run locally:

```powershell
cd D:\ELEC5619_Practical05_Group_3\backend
.\gradlew.bat test --tests "*RegistrationRulesIntegrationTest" --no-daemon --max-workers=1
.\gradlew.bat test --no-daemon --max-workers=1
```

## Applying the source bundle

This bundle builds on the completed SCRUM-19 session-state work. With a clean working tree on feature/SCRUM-19-login, create feature/SCRUM-17-registration-rules. Merge the backend, frontend and docs folders into your existing project, replacing matching files only. The bundle does not include AppLayout, navigation CSS, routing or member-management files.

If SCRUM-19 is still unmerged, target feature/SCRUM-19-login in the new PR; retarget main after its dependency is merged and check the diff.
