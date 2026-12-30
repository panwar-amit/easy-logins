package com.github.panwaramit.easy.logins

import com.nimbusds.jose.JOSEException
import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.KeySourceException
import com.nimbusds.jose.jwk.source.JWKSource
import com.nimbusds.jose.jwk.source.JWKSourceBuilder
import com.nimbusds.jose.proc.BadJOSEException
import com.nimbusds.jose.proc.JWSVerificationKeySelector
import com.nimbusds.jose.proc.SecurityContext
import com.nimbusds.jose.util.DefaultResourceRetriever
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import com.nimbusds.jwt.proc.DefaultJWTProcessor
import groovy.transform.CompileStatic
import jakarta.annotation.Resource
import org.slf4j.Logger
import org.slf4j.LoggerFactory

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.ParseException
import java.util.concurrent.ConcurrentHashMap

/**
 * Checks an ID token: signed by the provider, made for this shop, new, and asked for by the browser that sends it. The browser has made up a
 * secret and has given only its hash to the provider, so a token that somebody else has got hold of is worth nothing without the secret.
 */
@CompileStatic
class IdTokenCheck {

    private static final Logger LOG = LoggerFactory.getLogger(IdTokenCheck)
    private static final int MAX_LENGTH = 8192
    private static final long CLOCKS_DIFFER = 60_000L

    @Resource(name = 'easyLoginSettings')
    LoginSettings settings

    private final Map<String, JWKSource<SecurityContext>> keys = new ConcurrentHashMap<>()

    Person check(LoginProvider provider, String site, String token, String secret) {
        if (!token || token.length() > MAX_LENGTH || !secret || secret.length() < 32 || secret.length() > 256) {
            throw new LoginException(400, 'BAD_REQUEST', 'The request is not valid')
        }
        JWTClaimsSet claims = signed(provider, token)
        String reason = wrong(provider, site, claims, secret)
        if (reason) {
            LOG.warn('A login with {} was refused: {}', provider.id, reason)
            throw refused()
        }
        return new Person(subject: claims.subject, email: text(claims, 'email')?.toLowerCase(Locale.ROOT),
                // Apple sends this as a text
                emailVerified: String.valueOf(claims.getClaim('email_verified')) == 'true',
                firstName: text(claims, 'given_name'), lastName: text(claims, 'family_name'))
    }

    private JWTClaimsSet signed(LoginProvider provider, String token) {
        DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>()
        processor.setJWSKeySelector(new JWSVerificationKeySelector<SecurityContext>(JWSAlgorithm.RS256, source(settings.keysUrl(provider))))
        // All claims are checked in wrong()
        processor.setJWTClaimsSetVerifier(null)
        try {
            return processor.process(SignedJWT.parse(token), null)
        } catch (KeySourceException e) {
            LOG.error('The public keys of {} can not be read', provider.id, e)
            throw new LoginException(503, 'NOT_AVAILABLE', "${provider.name} does not answer".toString())
        } catch (ParseException | BadJOSEException | JOSEException e) {
            LOG.warn('A login with {} was refused: the signature is not valid ({})', provider.id, e.class.simpleName)
            throw refused()
        }
    }

    private String wrong(LoginProvider provider, String site, JWTClaimsSet claims, String secret) {
        long now = System.currentTimeMillis()
        if (!provider.issuers.contains(claims.issuer)) {
            return 'other issuer'
        }
        if (claims.audience != [settings.clientId(provider, site)]) {
            return 'made for another application'
        }
        if (claims.expirationTime == null || claims.expirationTime.time < now - CLOCKS_DIFFER) {
            return 'expired'
        }
        if (claims.issueTime == null || claims.issueTime.time > now + CLOCKS_DIFFER || claims.issueTime.time < now - settings.maxAge() * 1000L) {
            return 'too old'
        }
        if (!claims.subject) {
            return 'no subject'
        }
        byte[] expected = hash(secret).getBytes(StandardCharsets.US_ASCII)
        if (!MessageDigest.isEqual(expected, (text(claims, 'nonce') ?: '').getBytes(StandardCharsets.UTF_8))) {
            return 'other browser'
        }
        return null
    }

    /** The keys are kept, read again when a new one is used, and an old list helps while the provider does not answer. */
    private JWKSource<SecurityContext> source(String url) {
        return keys.computeIfAbsent(url) { String u ->
            JWKSourceBuilder.<SecurityContext> create(URI.create(u).toURL(), new DefaultResourceRetriever(3000, 3000, 100_000))
                    .retrying(true).outageTolerant(6 * 3600 * 1000L).build()
        }
    }

    static String hash(String secret) {
        return MessageDigest.getInstance('SHA-256').digest(secret.getBytes(StandardCharsets.UTF_8)).encodeHex().toString()
    }

    private static String text(JWTClaimsSet claims, String name) {
        Object value = claims.getClaim(name)
        return value instanceof String ? ((String) value).trim() ?: null : null
    }

    private static LoginException refused() {
        return new LoginException(401, 'REFUSED', 'The login is not valid')
    }
}
