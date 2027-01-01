# Easy Logins

Sign in with Google and with Apple for SAP Commerce. The extensions use the [Easy Extension Framework](https://sap.github.io/easy-extension-framework), so you install and update them in a running system, **without a build or a new deployment**.

| Extension | Does | Library for the storefront |
|---|---|---|
| [easygooglelogin](easygooglelogin/README.md) | Login with Google | [@amitpanwar/easy-google-login-sap](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/easy-google-login) |
| [easyapplelogin](easyapplelogin/README.md) | Login with Apple | [@amitpanwar/easy-apple-login-sap](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/easy-apple-login) |
| [easysociallogin](easysociallogin/README.md) | What both need: checks the login, finds or creates the customer | |

## Add this repository to SAP Commerce

You need SAP Commerce 2211 with OCC and with a version of the Easy Extension Framework that has the issues [574](https://github.com/SAP/easy-extension-framework/issues/574), [575](https://github.com/SAP/easy-extension-framework/issues/575), [576](https://github.com/SAP/easy-extension-framework/issues/576), [577](https://github.com/SAP/easy-extension-framework/issues/577), [578](https://github.com/SAP/easy-extension-framework/issues/578) and [580](https://github.com/SAP/easy-extension-framework/issues/580). Import this ImpEx in the administration console, or create the same entry in Backoffice under Easy Repositories:

```
INSERT_UPDATE EasyGitRepository; code[unique = true]; name       ; url                                              ; branch
                               ; easy-logins        ; Easy Logins; https://github.com/panwar-amit/easy-logins.git ; main
```

[Update the repository](https://sap.github.io/easy-extension-framework/latest/updating-the-repository/). Then [install](https://sap.github.io/easy-extension-framework/latest/installing-an-easy-extension/) `easysociallogin` first, and after it what you want to offer.

An installation runs in the background. Backoffice shows how it ends. In a cluster, one node needs the node group `integration`. Without it the framework skips the ImpEx of an extension. For one node: `cluster.node.groups=integration`.

## Build and test

The repository is a Gradle project with the [easy-gradle-plugin](https://plugins.gradle.org/plugin/io.github.yannickrobin.easy-gradle-plugin). You need Java 21 and a local SAP Commerce that is built and has the Easy Extension Framework. It does not have to run.

Say once where it is, in `~/.gradle/gradle.properties`. More settings are comments in [gradle.properties](gradle.properties). **Never commit a key.**

```properties
sap.commerce.easy.platform.home=/path/to/hybris
```

```bash
./gradlew build
```

These tests run outside SAP Commerce. [checks/check_shop.py](checks/check_shop.py) proves the rest with a running shop. It plays Google and Apple with a key of its own, so it needs no account there. **It creates customers, and the setting `keysUrl` that it needs lets the owner of that key sign in as anybody. Only for a shop on your own computer, and take the setting out again.**

## Licence

[Apache 2.0](LICENSE)
