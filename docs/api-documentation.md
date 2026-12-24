# API Documentation

Base path: `/api/v1`. JSON request/response. Authenticated endpoints require `Authorization: Bearer <accessToken>`.

## Authentication
- `POST /auth/register` — `{ "email": "alice@example.com", "password": "at-least-12-chars" }`
- `POST /auth/login` — `{ "email": "alice@example.com", "password": "..." }`
- `POST /auth/refresh` — `{ "refreshToken": "..." }`; rotates refresh token.
- `POST /auth/logout` — `{ "refreshToken": "..." }`; revokes refresh token.

## Wallets
- `POST /wallets` — `{ "currency": "INR" }`
- `GET /wallets`
- `GET /wallets/{walletId}`

## Transfers and ledger
- `POST /transfers` — requires `Idempotency-Key`; body contains `sourceWalletId`, `destinationWalletId`, `amount`, optional `reference`.
- `GET /transfers/{transferId}` — visible to sender or recipient.
- `GET /transactions?limit=20&offset=0`
- `GET /wallets/{walletId}/ledger?limit=20&offset=0`

## Admin (ROLE_ADMIN)
- `GET /admin/users`
- `GET /admin/transfers`
- `GET /admin/audit-logs`

## Error format
Errors use RFC 9457-style `ProblemDetail` with `code`, `timestamp` and `path` properties. Validation errors return HTTP 400; unauthenticated requests 401; forbidden operations 403; missing resources 404; conflicts 409.
