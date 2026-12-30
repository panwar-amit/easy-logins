import com.github.panwaramit.easy.logins.LoginProvider

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    easyappleloginProvider(LoginProvider) {
        id = 'apple'
        name = 'Apple'
        prefix = 'easyapplelogin'
        issuers = ['https://appleid.apple.com']
        keysUrl = 'https://appleid.apple.com/auth/keys'
    }
    addToList('easyLoginSettings.providers', 'easyappleloginProvider')
}

logger.info "[${extension.id}] beans registered"
