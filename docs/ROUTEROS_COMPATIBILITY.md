# MikroTik Cards — RouterOS compatibility plan

## Supported target families

| RouterOS | Connection transport | User Manager integration |
|---|---|---|
| 6.49.x (including 6.49.15) | Native MikroTik Binary API; API-SSL preferred when certificates are configured | Legacy User Manager command tree and package checks |
| 7.x | HTTPS REST API preferred; Binary API fallback | New User Manager command tree; verify the extra package and feature availability |

The application must detect the exact RouterOS version at connection time. The user-selected family is only a hint and must never override the detected version.

## Important compatibility facts

- RouterOS REST API starts with v7.1beta4; it is not a RouterOS 6 transport.
- RouterOS 7 has a redesigned User Manager. Its configuration/database is not directly converted during a v6-to-v7 upgrade; MikroTik documents a separate legacy database migration command.
- User Manager is an optional package in RouterOS 7 and must be checked on the target router.
- The HotSpot local-user menu (/ip/hotspot/user) and User Manager are different systems. The app must not claim that creating a HotSpot local user creates a User Manager subscriber.

## Security requirements

- Never persist router passwords in HTML, JavaScript, localStorage, exported designs, or logs.
- Keep network authentication and requests in native Android code, not browser JavaScript.
- Prefer HTTPS with certificate validation for REST and API-SSL where configured.
- Use a dedicated least-privilege router account; do not recommend the default full-access admin account.
- Restrict management access to the LAN or a VPN. Do not expose management ports directly to the public internet.
- Start with read-only discovery and connection tests. Require explicit confirmation before creating subscribers or changing router configuration.

## Planned implementation sequence

1. Version discovery and transport negotiation.
2. Read-only connection test and router identity/resource information.
3. User Manager/package/profile discovery for each version family.
4. Preview batch and validate duplicate usernames before writing.
5. Create users in the correct User Manager implementation and verify each result.
6. Print/export cards only for verified records; maintain a local operation log and backup/export.

## Current UI status

The app now has a RouterOS compatibility panel to select v6/v7 transport expectations. This panel is a configuration/roadmap UI only; live router communication is not implemented by this commit.
