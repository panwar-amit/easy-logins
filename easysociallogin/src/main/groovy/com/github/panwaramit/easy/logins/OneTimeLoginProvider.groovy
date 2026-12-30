package com.github.panwaramit.easy.logins

import de.hybris.platform.core.Registry
import de.hybris.platform.core.enums.SAPUserVerificationPurpose
import de.hybris.platform.core.model.user.CustomerModel
import de.hybris.platform.core.servicelayer.user.UserVerificationTokenAndUserData
import de.hybris.platform.jalo.user.User
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.servicelayer.user.UserVerificationTokenService
import de.hybris.platform.util.Config
import groovy.transform.CompileStatic
import jakarta.annotation.Resource
import org.springframework.security.authentication.AuthenticationProvider
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.CredentialsContainer

/**
 * Lets a customer in with a one-time token of SAP Commerce. SAP's own check can do that too, but only with otp.customer.login.enabled, and then no
 * customer can sign in with a password alone any more. This check comes after SAP's and has nothing to say about any other sign-in.
 */
@CompileStatic
class OneTimeLoginProvider implements AuthenticationProvider {

    AuthenticationProvider accountCheck

    @Resource
    UserVerificationTokenService userVerificationTokenService

    @Resource
    ModelService modelService

    @Override
    Authentication authenticate(Authentication authentication) {
        if (!isOneTimeToken(authentication)) {
            return null
        }
        CustomerModel customer = redeem(authentication.name, (String) authentication.credentials)
        if (customer == null) {
            throw new BadCredentialsException('Bad credentials')
        }
        User user = (User) modelService.getSource(customer)
        UsernamePasswordAuthenticationToken recognized = UsernamePasswordAuthenticationToken.unauthenticated(customer.uid, new RecognizedCustomer(user))
        recognized.details = authentication.details
        Authentication result = accountCheck.authenticate(recognized)
        if (result instanceof CredentialsContainer) {
            ((CredentialsContainer) result).eraseCredentials()
        }
        return result
    }

    @Override
    boolean supports(Class<?> type) {
        return UsernamePasswordAuthenticationToken.isAssignableFrom(type)
    }

    /** With SAP's own one-time passwords switched on, SAP's check accepts the same tokens. */
    private boolean isOneTimeToken(Authentication authentication) {
        String prefix = "<${property('otp.customer.login.token.purpose.short.name', 'OTH')}[".toString()
        return authentication.credentials instanceof String && authentication.name?.startsWith(prefix) &&
                property('otp.customer.login.enabled', 'false') != 'true' && isReady()
    }

    /** A token works once. SAP's service deletes it, also after too many wrong codes. */
    private CustomerModel redeem(String tokenId, String code) {
        UserVerificationTokenAndUserData found = userVerificationTokenService.lookupTokenWithUser(SAPUserVerificationPurpose.LOGIN, tokenId)
        if (found?.token == null || !(found.user instanceof CustomerModel)) {
            return null
        }
        return userVerificationTokenService.handleOneTimeTokenVerification(found.token, code) ? (CustomerModel) found.user : null
    }

    protected boolean isReady() {
        return Registry.hasCurrentTenant()
    }

    protected String property(String key, String otherwise) {
        return Config.getString(key, otherwise)
    }
}
