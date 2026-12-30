package com.github.panwaramit.easy.logins

import groovy.transform.CompileStatic

/** Somebody who knows the customer, such as Google. Each comes from an extension of its own, which adds it to easyLoginSettings. */
@CompileStatic
class LoginProvider {

    /** For example google. It is part of the key of connected logins, so it must never change. */
    String id

    /** For customers and staff. */
    String name

    /** The start of its properties, for example easygooglelogin. */
    String prefix

    /** Who may have signed an ID token. */
    List<String> issuers = []

    /** Where the public keys are. */
    String keysUrl
}
