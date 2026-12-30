package com.github.panwaramit.easy.logins

import de.hybris.platform.jalo.c2l.Language
import de.hybris.platform.jalo.user.LoginToken
import de.hybris.platform.jalo.user.User
import groovy.transform.CompileStatic

/** Tells SAP's check that the customer is known already. It exists only in memory and never comes from a request. */
@CompileStatic
class RecognizedCustomer implements LoginToken {

    final User user

    RecognizedCustomer(User user) {
        this.user = user
    }

    /** SAP compares this with what is stored for the user. */
    @Override
    String getPassword() {
        return user.encodedPassword
    }

    @Override
    Language getLanguage() {
        return null
    }

    @Override
    String getValue() {
        return null
    }

    @Override
    String toString() {
        return 'RecognizedCustomer'
    }
}
