package com.nexvary.voice

import java.net.URI

internal object EngineEndpoint {
    fun normalize(input: String, allowLocalHttp: Boolean = BuildConfig.DEBUG): String {
        val address = input.trim().trimEnd('/')
        val uri = runCatching { URI(address) }.getOrNull()
        require(uri != null && uri.host != null && uri.rawUserInfo == null &&
            uri.rawQuery == null && uri.rawFragment == null &&
            (uri.port == -1 || uri.port in 1..65535)) {
            "أدخل رابط خادم HTTPS صالحًا."
        }
        require(uri.scheme == "https" || uri.scheme == "http" && allowLocalHttp &&
            uri.host in setOf("10.0.2.2", "127.0.0.1", "localhost", "[::1]")) {
            "يلزم خادم HTTPS؛ يتاح HTTP المحلي فقط في نسخة الاختبار."
        }
        return address
    }
}
