package com.zsz.zkit.core

/**
 * 赞助配置由宿主软件传入，组件本身不内置任何收款链接。
 * methods 支持 1 个或多个方式：只传一个链接时弹窗只显示一个方式。
 */
data class SponsorConfig(
    val methods: List<SponsorMethod>,
    val disclaimer: String,
) {
    init {
        require(methods.isNotEmpty()) { "赞助配置至少需要一个方式" }
    }
}

data class SponsorMethod(
    val label: String,
    /** 二维码内容，由宿主提供。 */
    val link: String,
    /** 可选直达地址；非空时弹窗显示「直接打开」按钮（如支付宝 deep link）。 */
    val directUrl: String? = null,
    val hint: String = "",
)

object SponsorLinks {
    /** 由宿主传入的支付宝收款链接构造 deep link；二维码内容仍使用原始 link。 */
    fun alipayDirectUrl(link: String): String {
        val encoded = java.net.URLEncoder.encode(link, "UTF-8")
        return "alipays://platformapi/startapp?appId=20000067&url=$encoded"
    }
}
