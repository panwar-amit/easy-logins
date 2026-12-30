package com.github.panwaramit.easy.logins

import groovy.transform.CompileStatic

/** What Google or Apple has said about somebody, after the check. */
@CompileStatic
class Person {

    /** Never changes, also if the e-mail address does. */
    String subject

    /** In small letters, or null. */
    String email

    boolean emailVerified

    String firstName

    String lastName
}
