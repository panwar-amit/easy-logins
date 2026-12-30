package com.github.panwaramit.easy.logins

import com.sap.cx.boosters.easy.core.spring.beans.LoadBeansService
import groovy.transform.CompileDynamic
import groovy.transform.CompileStatic
import jakarta.annotation.Resource
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationContext
import org.springframework.context.ApplicationContextAware
import org.springframework.security.authentication.AuthenticationProvider
import org.springframework.security.authentication.ProviderManager
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.web.context.WebApplicationContext

/**
 * Adds a check to the sign-in server of SAP Commerce, after SAP's own checks. Those come first and stay as they are.
 *
 * The filters of Spring Security hold their checks outside of the application context, so replacing a bean would not reach them. The framework
 * sets the list when the extension is loaded, and again without the check when it is uninstalled.
 */
@CompileStatic
class SignInServer implements ApplicationContextAware {

    private static final Logger LOG = LoggerFactory.getLogger(SignInServer)
    private static final String CONTEXT = '/authorizationserver'

    @Resource
    LoadBeansService loadBeansService

    private ApplicationContext applicationContext

    private List<AuthenticationProvider> providers = []

    @Override
    void setApplicationContext(ApplicationContext context) {
        applicationContext = context
    }

    List<AuthenticationProvider> getProviders() {
        return providers
    }

    void setProviders(List<AuthenticationProvider> added) {
        // The framework registers the beans in some web applications too. One check is enough
        if (!(applicationContext instanceof WebApplicationContext)) {
            List<ProviderManager> managers = managers()
            if (managers.isEmpty()) {
                throw new IllegalStateException("The sign-in of ${CONTEXT} was not found, so nobody could log in with Google or Apple")
            }
            managers.each { ProviderManager m -> exchange(m.providers, added) }
            LOG.info('The sign-in server has {} check(s) of this extension', added.size())
        }
        providers = added
    }

    /** An earlier installation has the same class name, but another class. */
    static void exchange(List<AuthenticationProvider> all, List<AuthenticationProvider> added) {
        all.removeAll { AuthenticationProvider p -> p.class.name == OneTimeLoginProvider.name }
        all.addAll(added)
    }

    protected List<ProviderManager> managers() {
        WebApplicationContext web = loadBeansService.getWebApplicationContext(CONTEXT)
        if (web == null) {
            return []
        }
        List<ProviderManager> found = []
        web.getBeansOfType(SecurityFilterChain).values().each { SecurityFilterChain chain ->
            chain.filters.findAll { it instanceof UsernamePasswordAuthenticationFilter }.each { Object filter ->
                Object manager = manager(filter)
                if (manager instanceof ProviderManager) {
                    found << (ProviderManager) manager
                }
            }
        }
        return found
    }

    /** Spring gives it to subclasses only. */
    @CompileDynamic
    private static Object manager(Object filter) {
        return filter.getAuthenticationManager()
    }
}
