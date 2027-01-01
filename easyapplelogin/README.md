# Easy Apple Login

Customers sign in to the storefront with Apple. [easysociallogin](../easysociallogin/README.md) does the work, and says what happens with accounts that exist.

## Install

**1. Get a Services ID** in the [Apple Developer account](https://developer.apple.com/account/resources/identifiers/list). You need a paid membership of the Apple Developer Program.

1. Create an identifier of the type **App ID**, and switch on **Sign in with Apple** for it.
2. Create an identifier of the type **Services ID**, for example `com.example.shop.login`. This name is the client ID.
3. Switch on **Sign in with Apple** for it, and choose **Configure**. Take the App ID from before. Add the domain of the storefront, and as return URL its address without a path, for example `https://shop.example.com`.

**2. Set it** in `hybris/config/local.properties`, and restart. In SAP Commerce Cloud: Cloud Portal, properties of the environment.

```properties
easyapplelogin.clientId=<client ID>
```

Without it, the login is not offered. It is no secret: every browser gets it. **You need no client secret and no private key.** If you have one, keep it out of here.

**3. Install** [easysociallogin](../easysociallogin/README.md), then this extension, as the [main README](../README.md) says.

**4. Add the library** [@amitpanwar/easy-apple-login-sap](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/easy-apple-login) to the storefront.

**`localhost` does not work.** Apple wants a public domain with HTTPS.

## E-mail to hidden addresses

Customers can hide their address. The shop then gets one that ends in `@privaterelay.appleid.com`. **Apple passes on e-mail from the shop only if you register the sender** in the Apple Developer account under Services, Sign in with Apple for Email Communication. Without it, these customers get no order confirmation.

Apple gives the name of a customer only at the very first login. Customers can change it in their account.

## Settings

Both are optional:

```properties
# Another client ID for one site
easyapplelogin.clientId.apparel-uk-spa=<client ID>
# The sites that offer the login. All sites if you say nothing
easyapplelogin.sites=electronics-spa,apparel-uk-spa
```

## Uninstall

The button disappears. Customers and orders stay. Who only used Apple needs "Forgot password" from then on.
