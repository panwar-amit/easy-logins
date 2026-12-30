import com.github.panwaramit.easy.logins.LoginProvider

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    easygoogleloginProvider(LoginProvider) {
        id = 'google'
        name = 'Google'
        prefix = 'easygooglelogin'
        issuers = ['https://accounts.google.com', 'accounts.google.com']
        keysUrl = 'https://www.googleapis.com/oauth2/v3/certs'
    }
    addToList('easyLoginSettings.providers', 'easygoogleloginProvider')
}

logger.info "[${extension.id}] beans registered"
