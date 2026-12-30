package com.github.panwaramit.easy.logins

import de.hybris.platform.util.Config
import groovy.transform.CompileStatic

/** What is set up. A provider without a client ID is not offered. */
@CompileStatic
class LoginSettings {

    /** The extensions of the providers add theirs. */
    List<LoginProvider> providers = []

    /** The client ID for the site, or the one for all sites. It is public. */
    String clientId(LoginProvider provider, String site) {
        return property("${provider.prefix}.clientId.${site}".toString(), '') ?: property(provider.prefix + '.clientId', '')
    }

    /** The other place for the public keys is only for tests. */
    String keysUrl(LoginProvider provider) {
        return property(provider.prefix + '.keysUrl', provider.keysUrl)
    }

    int maxAge() {
        return property('easysociallogin.maxAge', '300') as int
    }

    List<LoginProvider> of(String site) {
        if (!site) {
            return []
        }
        return providers.findAll { LoginProvider p ->
            List<String> sites = property(p.prefix + '.sites', '').tokenize(', ')
            return clientId(p, site) && (sites.isEmpty() || sites.contains(site))
        }
    }

    LoginProvider find(String site, String id) {
        return of(site).find { LoginProvider p -> p.id == id }
    }

    protected String property(String key, String otherwise) {
        return Config.getString(key, otherwise)?.trim() ?: otherwise
    }
}
