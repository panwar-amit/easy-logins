package com.github.panwaramit.easy.logins

import groovy.transform.CompileStatic

/** A login that does not work, with a code for the storefront. */
@CompileStatic
class LoginException extends RuntimeException {

    final int status
    final String code

    LoginException(int status, String code, String message) {
        super(message)
        this.status = status
        this.code = code
    }
}
