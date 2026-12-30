import com.github.panwaramit.easy.logins.*
import com.github.panwaramit.easy.logins.web.*
import de.hybris.platform.spring.security.CoreAuthenticationProvider

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    easyLoginSettings(LoginSettings)
    easyLoginIdTokenCheck(IdTokenCheck)
    easyLoginIdentityStore(IdentityStore)
    easyLoginCustomers(LoginCustomers)

    // SAP's own check of accounts (disabled, deactivated, last login, audit), for customers that this extension has already recognized.
    // The user id of a site with its own customers is complete here, so nothing may be added to it.
    easyLoginAccountCheck(CoreAuthenticationProvider) {
        userDetailsService = ref('wsUndecoratedUserDetailsService')
    }
    easyLoginOneTimeLogin(OneTimeLoginProvider) {
        accountCheck = ref('easyLoginAccountCheck')
    }
    easyLoginSignInServer(SignInServer)
    addToList('easyLoginSignInServer.providers', 'easyLoginOneTimeLogin')

    easyLoginsController(LoginsController)
    easyLoginTokenController(TokenController)
}

logger.info "[${extension.id}] beans registered"
