package com.github.panwaramit.easy.logins

import de.hybris.platform.basecommerce.model.site.BaseSiteModel
import de.hybris.platform.commercefacades.verificationtoken.AuthenticationStrategy
import de.hybris.platform.commerceservices.customer.CustomerAccountService
import de.hybris.platform.commerceservices.customer.DuplicateUidException
import de.hybris.platform.commerceservices.enums.SiteChannel
import de.hybris.platform.commerceservices.strategies.CustomerNameStrategy
import de.hybris.platform.core.model.user.CustomerModel
import de.hybris.platform.core.model.user.UserModel
import de.hybris.platform.servicelayer.exceptions.ModelSavingException
import de.hybris.platform.servicelayer.i18n.CommonI18NService
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.servicelayer.user.UserService
import de.hybris.platform.tx.Transaction
import de.hybris.platform.tx.TransactionBody
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

import java.security.SecureRandom

/**
 * Finds the customer of a login, or creates one.
 *
 * An account that already exists is never joined by its e-mail address alone: the shop has not checked who registered it, so somebody could have
 * prepared an account for a stranger's address. The customer shows once with the password that the account is theirs.
 */
@CompileStatic
class LoginCustomers {

    private static final int MAX_NAME = 100

    @Resource(name = 'easyLoginIdentityStore')
    IdentityStore store

    @Resource
    UserService userService

    @Resource
    ModelService modelService

    @Resource
    CustomerAccountService customerAccountService

    @Resource
    CustomerNameStrategy customerNameStrategy

    @Resource
    CommonI18NService commonI18NService

    /** Also counts wrong passwords, so that SAP Commerce can lock the account. */
    @Resource(name = 'loginAuthenticationStrategy')
    AuthenticationStrategy passwords

    /**
     * @param password of the account that already exists, or null
     * @return the customer, or null if the account must be connected with its password first
     */
    CustomerModel find(LoginProvider provider, BaseSiteModel site, Person person, String password) {
        try {
            return findOrCreate(provider, site, person, password)
        } catch (DuplicateUidException | ModelSavingException e) {
            // Two tabs at the same moment: the other one was first, so now there is something to find
            return findOrCreate(provider, site, person, password)
        }
    }

    private CustomerModel findOrCreate(LoginProvider provider, BaseSiteModel site, Person person, String password) {
        String scope = site.dataIsolationEnabled ? site.uid : ''
        CustomerModel known = store.find(provider, scope, person.subject)
        if (known != null) {
            return known
        }
        if (!person.email) {
            throw new LoginException(422, 'NO_EMAIL', "${provider.name} has not given an e-mail address".toString())
        }
        if (!person.emailVerified) {
            throw new LoginException(422, 'EMAIL_NOT_VERIFIED', "${provider.name} has not checked the e-mail address".toString())
        }
        if (userService.isUserExisting(person.email)) {
            return connect(provider, scope, person, password)
        }
        if (site.channel == SiteChannel.B2B) {
            throw new LoginException(403, 'NO_ACCOUNT', 'An account for this site comes from your company')
        }
        return (CustomerModel) inTransaction { create(provider, scope, person) }
    }

    private CustomerModel connect(LoginProvider provider, String scope, Person person, String password) {
        UserModel user = userService.getUserForUID(person.email)
        if (!(user instanceof CustomerModel)) {
            throw new LoginException(403, 'NO_ACCOUNT', 'This account can not be used in the shop')
        }
        if (!password) {
            return null
        }
        // A locked account gets the same answer, so that nobody can go on guessing
        if (isLocked(user) || !passwords.authenticate(person.email, password)) {
            throw new LoginException(403, 'WRONG_PASSWORD', 'The password is not correct')
        }
        store.connect(provider, scope, person.subject, (CustomerModel) user)
        return (CustomerModel) user
    }

    private CustomerModel create(LoginProvider provider, String scope, Person person) {
        CustomerModel customer = modelService.create(CustomerModel)
        customer.uid = person.email
        customer.originalUid = person.email
        customer.name = customerNameStrategy.getName(name(person.firstName) ?: person.email.tokenize('@').first(), name(person.lastName) ?: '').trim()
        customer.sessionLanguage = commonI18NService.currentLanguage
        customer.sessionCurrency = commonI18NService.currentCurrency
        // Nobody knows this password. The customer can set one with "Forgot password"
        customerAccountService.register(customer, unknownPassword())
        store.connect(provider, scope, person.subject, customer)
        return customer
    }

    /** All or nothing: a customer without the connection would be asked for a password that nobody knows. */
    protected Object inTransaction(Closure work) {
        return Transaction.current().execute(new TransactionBody() {
            @Override
            Object execute() {
                return work.call()
            }
        })
    }

    /** After too many wrong passwords SAP Commerce locks an account for some time, and does not take the mark away when the time is over. */
    static boolean isLocked(UserModel user) {
        return user.loginDisabled && (user.loginDisabledUntil == null || user.loginDisabledUntil.after(new Date()))
    }

    private static String name(String text) {
        String clean = text?.replaceAll(/[\p{Cntrl}<>]/, ' ')?.trim()
        return clean ? clean.take(MAX_NAME) : null
    }

    private static String unknownPassword() {
        byte[] bytes = new byte[32]
        new SecureRandom().nextBytes(bytes)
        // The ending fulfils the usual rules for passwords
        return bytes.encodeBase64Url().toString() + 'aA1!'
    }
}
