# Easy Google Login

Customers sign in to the storefront with Google. [easysociallogin](../easysociallogin/README.md) does the work, and says what happens with accounts that exist.

## Install

**1. Get a client ID** in the [Google Cloud Console](https://console.cloud.google.com/auth/clients). It is free.

1. Create a project, or choose one.
2. Under **Branding**, give the name of the shop and your contact address.
3. Under **Audience**, choose **External**. While the status is "Testing", only the test users in the list can log in. For everybody: **Publish app**.
4. Under **Clients**, create a client of the type **Web application**. Under **Authorised JavaScript origins**, add each address of the storefront, for example `https://shop.example.com`. For your computer, add both `http://localhost` and `http://localhost:4200`.
5. Copy the client ID. It ends in `.apps.googleusercontent.com`.

**2. Set it** in `hybris/config/local.properties`, and restart. In SAP Commerce Cloud: Cloud Portal, properties of the environment.

```properties
easygooglelogin.clientId=<client ID>
```

Without it, the login is not offered. It is no secret: every browser gets it. **You need no client secret and no private key.** If you have one, keep it out of here.

**3. Install** [easysociallogin](../easysociallogin/README.md), then this extension, as the [main README](../README.md) says.

**4. Add the library** [@amitpanwar/easy-google-login-sap](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/easy-google-login) to the storefront.

A change at Google can take some minutes. "The given client ID is not found" means a wrong client ID, and "The given origin is not allowed" a missing address in step 1.

## Settings

Both are optional:

```properties
# Another client ID for one site
easygooglelogin.clientId.apparel-uk-spa=<client ID>
# The sites that offer the login. All sites if you say nothing
easygooglelogin.sites=electronics-spa,apparel-uk-spa
```

## Uninstall

The button disappears. Customers and orders stay. Who only used Google needs "Forgot password" from then on.
