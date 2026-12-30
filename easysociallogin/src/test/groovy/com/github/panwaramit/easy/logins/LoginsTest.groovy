package com.github.panwaramit.easy.logins

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.MACSigner
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jose.jwk.JWKSet
import com.nimbusds.jose.jwk.RSAKey
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.PlainJWT
import com.nimbusds.jwt.SignedJWT
import com.sun.net.httpserver.HttpServer
import de.hybris.platform.core.model.user.CustomerModel
import de.hybris.platform.core.model.user.UserModel
import de.hybris.platform.core.servicelayer.user.UserVerificationTokenAndUserData
import de.hybris.platform.servicelayer.user.UserVerificationTokenService
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.security.authentication.AuthenticationProvider
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken

import static org.junit.jupiter.api.Assertions.assertEquals
import static org.junit.jupiter.api.Assertions.assertFalse
import static org.junit.jupiter.api.Assertions.assertNotEquals
import static org.junit.jupiter.api.Assertions.assertNull
import static org.junit.jupiter.api.Assertions.assertSame
import static org.junit.jupiter.api.Assertions.assertThrows
import static org.junit.jupiter.api.Assertions.assertTrue

class LoginsTest {

    static final String SECRET = 'a-secret-that-only-this-browser-knows-1234'
    static RSAKey key
    static RSAKey foreign
    static HttpServer server

    Map<String, String> properties
    LoginProvider google = new LoginProvider(id: 'google', name: 'Google', prefix: 'easygooglelogin', issuers: ['https://accounts.google.com', 'accounts.google.com'])
    IdTokenCheck check

    @BeforeAll
    static void start() {
        key = new RSAKeyGenerator(2048).keyID('one').generate()
        foreign = new RSAKeyGenerator(2048).keyID('one').generate()
        server = HttpServer.create(new InetSocketAddress('127.0.0.1', 0), 0)
        server.createContext('/keys') { x ->
            byte[] body = new JWKSet(key.toPublicJWK()).toString().bytes
            x.sendResponseHeaders(200, body.length)
            x.responseBody.withCloseable { it.write(body) }
        }
        server.start()
    }

    @AfterAll
    static void stop() {
        server.stop(0)
    }

    @BeforeEach
    void setUp() {
        properties = ['easygooglelogin.clientId': 'client', 'easygooglelogin.keysUrl': "http://127.0.0.1:${server.address.port}/keys".toString()]
        check = new IdTokenCheck(settings: settings())
    }

    LoginSettings settings() {
        Map<String, String> values = properties
        LoginSettings settings = new LoginSettings() {
            @Override
            protected String property(String name, String otherwise) {
                return values.get(name) ?: otherwise
            }
        }
        settings.providers = [google]
        return settings
    }

    static JWTClaimsSet claims(Map changes = [:]) {
        long now = System.currentTimeMillis()
        Map all = [iss: 'https://accounts.google.com', aud: 'client', sub: '42', email: 'Ann@Example.com', email_verified: true, given_name: 'Ann',
                   family_name: 'Lee', nonce: IdTokenCheck.hash(SECRET), iat: new Date(now), exp: new Date(now + 3600_000)] + changes
        JWTClaimsSet.Builder builder = new JWTClaimsSet.Builder()
        all.each { k, v -> if (v != null) builder.claim(k as String, v) }
        return builder.build()
    }

    static String token(Map changes = [:], RSAKey by = key) {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID('one').build(), claims(changes))
        jwt.sign(new RSASSASigner(by))
        return jwt.serialize()
    }

    void refused(String token, String secret = SECRET) {
        assertEquals('REFUSED', assertThrows(LoginException) { check.check(google, 'site', token, secret) }.code)
    }

    @Test
    void readsWhoItIs() {
        Person person = check.check(google, 'site', token(), SECRET)
        assertEquals(['42', 'ann@example.com', true, 'Ann', 'Lee'], [person.subject, person.email, person.emailVerified, person.firstName, person.lastName])
    }

    @Test
    void understandsTheTextsOfApple() {
        assertTrue(check.check(google, 'site', token(email_verified: 'true'), SECRET).emailVerified)
        assertFalse(check.check(google, 'site', token(email_verified: 'false'), SECRET).emailVerified)
        assertFalse(check.check(google, 'site', token(email_verified: null), SECRET).emailVerified)
    }

    @Test
    void refusesForgedTokens() {
        refused(token([:], foreign))
        refused(new PlainJWT(claims()).serialize())
        // Signed with the public key as if it were a shared secret
        SignedJWT mac = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).keyID('one').build(), claims())
        mac.sign(new MACSigner(key.toRSAPublicKey().encoded))
        refused(mac.serialize())
        String[] parts = token().split('\\.')
        refused([parts[0], token(sub: '43').split('\\.')[1], parts[2]].join('.'))
        refused('no token at all')
    }

    @Test
    void refusesTokensThatAreNotForThisShopAndMoment() {
        long now = System.currentTimeMillis()
        refused(token(iss: 'https://evil.example.com'))
        refused(token(iss: null))
        refused(token(aud: 'another client'))
        refused(token(aud: ['client', 'another client']))
        refused(token(exp: new Date(now - 120_000)))
        refused(token(exp: null))
        refused(token(iat: new Date(now - 600_000)))
        refused(token(iat: null))
        refused(token(sub: null))
    }

    @Test
    void refusesATokenOfAnotherBrowser() {
        refused(token(), 'another-secret-that-is-long-enough-123456')
        refused(token(nonce: null))
        refused(token(nonce: SECRET))
        assertEquals('BAD_REQUEST', assertThrows(LoginException) { check.check(google, 'site', token(), 'short') }.code)
        assertEquals('BAD_REQUEST', assertThrows(LoginException) { check.check(google, 'site', token(), null) }.code)
    }

    @Test
    void saysWhenTheKeysCanNotBeRead() {
        properties['easygooglelogin.keysUrl'] = 'http://127.0.0.1:1/keys'
        assertEquals('NOT_AVAILABLE', assertThrows(LoginException) { check.check(google, 'site', token(), SECRET) }.code)
    }

    @Test
    void offersOnlyWhatIsSetUp() {
        assertEquals(['google'], settings().of('site')*.id)
        properties['easygooglelogin.sites'] = 'other, more'
        assertEquals([], settings().of('site'))
        assertEquals(['google'], settings().of('more')*.id)
        properties['easygooglelogin.clientId.more'] = 'own'
        assertEquals('own', settings().clientId(google, 'more'))
        properties.remove('easygooglelogin.clientId')
        assertEquals([], settings().of('other'))
    }

    @Test
    void keepsProvidersAndSitesApart() {
        LoginProvider apple = new LoginProvider(id: 'apple')
        assertNotEquals(IdentityStore.key(google, '', '42'), IdentityStore.key(apple, '', '42'))
        assertNotEquals(IdentityStore.key(google, 'a', '42'), IdentityStore.key(google, 'b', '42'))
        assertFalse(IdentityStore.key(google, '', '42').contains('42\n'))
    }

    /** Null means: ask the next one. */
    @Test
    void hasNothingToSayAboutOtherSignIns() {
        OneTimeLoginProvider provider = provider(null, null, null)
        assertNull(provider.authenticate(new UsernamePasswordAuthenticationToken('ann@example.com', 'secret')))
        assertNull(provider.authenticate(new UsernamePasswordAuthenticationToken('<LGN[abc]>', null)))
        properties['otp.customer.login.enabled'] = 'true'
        assertNull(provider.authenticate(new UsernamePasswordAuthenticationToken('<LGN[abc]>', 'code')))
    }

    /** SAP's checks stay where they are, and an extension that is loaded twice is there once. */
    @Test
    void addsItsCheckAfterTheOthers() {
        AuthenticationProvider sap = [authenticate: { it }, supports: { true }] as AuthenticationProvider
        List<AuthenticationProvider> all = [sap]
        OneTimeLoginProvider first = new OneTimeLoginProvider()
        OneTimeLoginProvider second = new OneTimeLoginProvider()
        SignInServer.exchange(all, [first] as List<AuthenticationProvider>)
        assertSame(sap, all[0])
        SignInServer.exchange(all, [second] as List<AuthenticationProvider>)
        assertEquals(2, all.size())
        assertSame(second, all[1])
        SignInServer.exchange(all, [])
        assertEquals([sap], all)
    }

    @Test
    void refusesTokensThatAreUnknownOrNotOfACustomer() {
        def token = new UsernamePasswordAuthenticationToken('<LGN[abc]>', 'code')
        AuthenticationProvider never = [authenticate: { throw new AssertionError('must not be asked') }, supports: { true }] as AuthenticationProvider
        assertThrows(BadCredentialsException) { provider(never, null, true).authenticate(token) }
        def of = { UserModel user -> new UserVerificationTokenAndUserData(token: new de.hybris.platform.core.model.user.SAPUserVerificationTokenModel(), user: user) }
        assertThrows(BadCredentialsException) { provider(never, of(new UserModel()), true).authenticate(token) }
        assertThrows(BadCredentialsException) { provider(never, of(new CustomerModel()), false).authenticate(token) }
    }

    @Test
    void knowsWhenALockIsOver() {
        long now = System.currentTimeMillis()
        assertFalse(LoginCustomers.isLocked(new CustomerModel()))
        assertTrue(LoginCustomers.isLocked(new CustomerModel(loginDisabled: true)))
        assertTrue(LoginCustomers.isLocked(new CustomerModel(loginDisabled: true, loginDisabledUntil: new Date(now + 60_000))))
        assertFalse(LoginCustomers.isLocked(new CustomerModel(loginDisabled: true, loginDisabledUntil: new Date(now - 60_000))))
    }

    OneTimeLoginProvider provider(AuthenticationProvider other, UserVerificationTokenAndUserData found, Boolean codeIsRight) {
        Map<String, String> values = properties
        UserVerificationTokenService tokens = [lookupTokenWithUser: { p, id -> found }, handleOneTimeTokenVerification: { t, c -> codeIsRight }] as UserVerificationTokenService
        OneTimeLoginProvider provider = new OneTimeLoginProvider() {
            @Override
            protected String property(String name, String otherwise) {
                return values.get(name) ?: (name.endsWith('short.name') ? 'LGN' : otherwise)
            }

            @Override
            protected boolean isReady() {
                return true
            }
        }
        provider.accountCheck = other
        provider.userVerificationTokenService = tokens
        return provider
    }
}
