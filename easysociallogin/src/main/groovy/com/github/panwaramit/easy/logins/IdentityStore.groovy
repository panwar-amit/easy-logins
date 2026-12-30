package com.github.panwaramit.easy.logins

import com.github.panwaramit.easy.logins.models.EasyLoginIdentityModel
import de.hybris.platform.core.model.user.CustomerModel
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.servicelayer.search.FlexibleSearchQuery
import de.hybris.platform.servicelayer.search.FlexibleSearchService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** Which login at a provider belongs to which customer. Only a hash of the provider's user id is kept. */
@CompileStatic
class IdentityStore {

    @Resource
    FlexibleSearchService flexibleSearchService

    @Resource
    ModelService modelService

    /** @param scope the site, if it has its own customers, otherwise empty */
    CustomerModel find(LoginProvider provider, String scope, String subject) {
        EasyLoginIdentityModel identity = row(key(provider, scope, subject))
        if (identity == null) {
            return null
        }
        CustomerModel customer = identity.customer
        if (customer == null || modelService.isRemoved(customer)) {
            // The customer was deleted. Whoever comes back starts again
            modelService.remove(identity)
            return null
        }
        return customer
    }

    void connect(LoginProvider provider, String scope, String subject, CustomerModel customer) {
        EasyLoginIdentityModel identity = modelService.create(EasyLoginIdentityModel)
        identity.identityKey = key(provider, scope, subject)
        identity.provider = provider.id
        identity.customer = customer
        modelService.save(identity)
    }

    private EasyLoginIdentityModel row(String key) {
        FlexibleSearchQuery query = new FlexibleSearchQuery('SELECT {pk} FROM {EasyLoginIdentity} WHERE {identityKey} = ?key')
        query.addQueryParameter('key', key)
        List<EasyLoginIdentityModel> rows = flexibleSearchService.<EasyLoginIdentityModel> search(query).result
        return rows ? rows.first() : null
    }

    static String key(LoginProvider provider, String scope, String subject) {
        return IdTokenCheck.hash([provider.id, scope, subject].join('\n'))
    }
}
