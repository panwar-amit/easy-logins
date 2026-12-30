# Easy Social Login

What the logins with Google and Apple have in common. Alone it offers nothing: install [easygooglelogin](../easygooglelogin/README.md) or [easyapplelogin](../easyapplelogin/README.md) too.

## What happens at a login

1. The provider gives the browser an ID token. The storefront sends it to SAP Commerce.
2. This extension checks it: signature, who made it, for which shop, how old it is, and that it was made for this browser.
3. It finds the customer, and gives the storefront a token of SAP Commerce that works once.
4. The storefront signs in with it, in the normal way. From there on it is a session like any other.

| The customer | Gets |
|---|---|
| Used this login before | Their account, also if their e-mail address at the provider has changed |
| Is new | A new account with the name and the e-mail address from the provider |
| Has an account with this e-mail address | One question for the password of that account. Then the two are connected. **The same e-mail address alone is never enough** |

An e-mail address that the provider has not confirmed is refused.

## Good to know

- **New customers have no password.** Who wants one uses "Forgot password".
- **B2B sites:** nobody gets an account by a login. The company creates it, and the customer connects it.
- **Wrong passwords** count here as in the normal sign-in. SAP Commerce locks an account only if a user group has a limit (`maxBruteForceLoginAttempts`), and as delivered none has. We advise you to set one.
- The shop keeps no token and no picture, only a hash that says which login belongs to which customer.
- The normal sign-in of the storefront must work first. If SAP Commerce says "Authorization not granted", the address of the storefront is missing in its OAuth client.

## Services

Under `/occ/v2/{baseSiteId}`:

| Service | Does |
|---|---|
| `GET /easy/logins` | The logins of the site, with their client IDs |
| `POST /easy/logins/token` | Checks an ID token. Gives a token for the sign-in, or asks for the password (`CONNECT`) |

A problem comes as `{"code": "...", "message": "..."}`.

## Uninstall

Uninstall the logins first, then this extension. Customers and orders stay. Customers who only used Google or Apple need "Forgot password" from then on.
