package com.github.panwaramit.easy.logins.web

import com.github.panwaramit.easy.logins.LoginProvider
import com.github.panwaramit.easy.logins.LoginSettings
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import de.hybris.platform.site.BaseSiteService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** Tells the storefront which logins the site offers. Only what every visitor may know. */
@CompileStatic
class LoginsController implements EasyRestServiceController {

    @Resource(name = 'easyLoginSettings')
    LoginSettings settings

    @Resource
    BaseSiteService baseSiteService

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        String site = baseSiteService.currentBaseSite?.uid
        List<Map<String, Object>> logins = settings.of(site).collect { LoginProvider p ->
            [id: p.id, name: p.name, clientId: settings.clientId(p, site)] as Map<String, Object>
        }
        return [responseCode: 200, body: [logins: logins]] as Map<String, Object>
    }
}
