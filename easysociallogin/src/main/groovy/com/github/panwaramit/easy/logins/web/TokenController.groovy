package com.github.panwaramit.easy.logins.web

import com.github.panwaramit.easy.logins.IdTokenCheck
import com.github.panwaramit.easy.logins.LoginCustomers
import com.github.panwaramit.easy.logins.LoginException
import com.github.panwaramit.easy.logins.LoginProvider
import com.github.panwaramit.easy.logins.LoginSettings
import com.github.panwaramit.easy.logins.Person
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import de.hybris.platform.basecommerce.model.site.BaseSiteModel
import de.hybris.platform.core.enums.SAPUserVerificationPurpose
import de.hybris.platform.core.model.user.CustomerModel
import de.hybris.platform.core.servicelayer.user.UserVerificationTokenData
import de.hybris.platform.servicelayer.user.UserVerificationTokenService
import de.hybris.platform.servicelayer.user.exceptions.TooManyActiveVerificationTokensException
import de.hybris.platform.site.BaseSiteService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * Takes the ID token of a provider and gives back a one-time token. The storefront sends that to the sign-in of SAP Commerce, as it does with a
 * user name and a password.
 */
@CompileStatic
class TokenController implements EasyRestServiceController {

    private static final Logger LOG = LoggerFactory.getLogger(TokenController)

    @Resource(name = 'easyLoginSettings')
    LoginSettings settings

    @Resource(name = 'easyLoginIdTokenCheck')
    IdTokenCheck idTokenCheck

    @Resource(name = 'easyLoginCustomers')
    LoginCustomers customers

    @Resource
    BaseSiteService baseSiteService

    @Resource
    UserVerificationTokenService userVerificationTokenService

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        try {
            if (!(ctx.body instanceof Map)) {
                throw new LoginException(400, 'BAD_REQUEST', 'The request is not valid')
            }
            return [responseCode: 200, body: login((Map) ctx.body)] as Map<String, Object>
        } catch (LoginException e) {
            return [responseCode: e.status, body: [code: e.code, message: e.message]] as Map<String, Object>
        } catch (TooManyActiveVerificationTokensException ignored) {
            return [responseCode: 429, body: [code: 'TOO_MANY', message: 'Too many logins. Wait some minutes']] as Map<String, Object>
        } catch (Exception e) {
            LOG.error('A login failed', e)
            return [responseCode: 503, body: [code: 'NOT_AVAILABLE', message: 'The login does not work at the moment']] as Map<String, Object>
        }
    }

    private Map<String, Object> login(Map body) {
        BaseSiteModel site = baseSiteService.currentBaseSite
        LoginProvider provider = settings.find(site?.uid, text(body, 'provider'))
        if (provider == null) {
            throw new LoginException(404, 'NO_LOGIN', 'The site does not offer this login')
        }
        Person person = idTokenCheck.check(provider, site.uid, text(body, 'idToken'), text(body, 'secret'))
        // Apple gives the name to the browser, and only the first time. It is not signed, so it is used as a name and for nothing else
        person.firstName = person.firstName ?: text(body, 'firstName')
        person.lastName = person.lastName ?: text(body, 'lastName')
        CustomerModel customer = customers.find(provider, site, person, text(body, 'password'))
        if (customer == null) {
            return [status: 'CONNECT', email: person.email] as Map<String, Object>
        }
        UserVerificationTokenData token = userVerificationTokenService.createToken(SAPUserVerificationPurpose.LOGIN, customer.uid)
        return [status: 'OK', tokenId: token.tokenId, tokenCode: token.tokenCode] as Map<String, Object>
    }

    private static String text(Map body, String key) {
        Object value = body.get(key)
        return value instanceof String && value ? (String) value : null
    }
}
