package com.askai.mam

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams

/**
 * Cửa hàng nhân vật (Google Play Billing, mua một lần, dùng mãi).
 *
 * Sản phẩm cần tạo trong Play Console → Kiếm tiền → Sản phẩm trong ứng dụng, đúng các mã:
 *   hero_gravity  (19.000 ₫) – Hắc Tinh và hiệu ứng hố đen hút cả màn hình
 *   hero_zap      (19.000 ₫) – Lôi Cầu và hiệu ứng sét giật dây chuyền
 *   hero_water    (19.000 ₫) – Thuỷ Cầu và hiệu ứng nước dâng cuốn trôi
 *   hero_fire     (19.000 ₫) – Hoả Cầu và hiệu ứng thiêu thành tro
 *   hero_wind     (19.000 ₫) – Phong Cầu và hiệu ứng gió lốc cuốn lên
 *   hero_earth    (19.000 ₫) – Thổ Cầu và hiệu ứng hoá đá vỡ vụn
 *   hero_light    (19.000 ₫) – Quang Cầu và hiệu ứng tan thành ánh sáng
 *   hero_dark     (19.000 ₫) – Ám Cầu và hiệu ứng bóng tối nuốt chửng
 *   pack_elements (79.000 ₫) – Bộ Nguyên Tố: cả 8 nhân vật hiệu ứng trên
 *   pack_all     (129.000 ₫) – Trọn gói: 8 nhân vật hiệu ứng + Xưởng tự tạo + nhân vật hiệu ứng ra sau này
 *   studio        (49.000 ₫) – Chỉ Xưởng, CHỈ chào bán cho ai đã có Bộ Nguyên Tố (79k + 49k ≈ trọn gói, không bị thiệt)
 * Bảng giá 3 bậc (từ 2.0): lẻ 19k → Bộ Nguyên Tố 79k → Trọn gói 129k.
 * Măm, Bà Tư, Ông Ba, Bé Mũm miễn phí (từ 1.5.2). Mã cũ hero_all / hero_granny… không bán nữa,
 * nhưng ai đã mua hero_all vẫn giữ Hắc Tinh.
 *
 * Quyền sở hữu được lưu tạm trong máy (để dùng khi không có mạng) và đối chiếu lại với Google Play
 * mỗi lần mở app: hoàn tiền thì tự khoá lại.
 */
object Store {
    const val ALL = "hero_all"
    const val STUDIO = "studio"
    const val PACK = "pack_elements"
    const val ALL_IN = "pack_all"

    const val GRAVITY = "hero_gravity"
    const val ZAP = "hero_zap"
    const val WATER = "hero_water"
    const val FIRE = "hero_fire"
    const val WIND = "hero_wind"
    const val EARTH = "hero_earth"
    const val LIGHT = "hero_light"
    const val DARK = "hero_dark"

    /**
     * TẠM THỜI MIỄN PHÍ 100% (đợt test kín App Hive): mọi nhân vật hiệu ứng + Xưởng đều mở.
     * Hết đợt test thì đổi về false. Sau này chỉ tính phí 3 thứ: hiệu ứng, câu hỏi tự đặt, AI trả lời ngay.
     */
    const val FREE_FOR_TESTING = true

    /** Nhân vật phải mua: các nhân vật hiệu ứng (Hắc Tinh, Lôi Cầu, Thuỷ Cầu…) và Xưởng. */
    fun isPaid(heroId: String) = !FREE_FOR_TESTING && isPaidLater(heroId)
    private fun isPaidLater(heroId: String) = heroId == Hero.GRAVITY || heroId == Hero.ZAP || heroId == Hero.WATER || heroId == Hero.FIRE || heroId == Hero.WIND ||
        heroId == Hero.EARTH || heroId == Hero.LIGHT || heroId == Hero.DARK || heroId == Hero.CUSTOM

    fun productOf(heroId: String) = if (heroId == Hero.CUSTOM) STUDIO else "hero_$heroId"
    val EFFECTS = listOf(GRAVITY, ZAP, WATER, FIRE, WIND, EARTH, LIGHT, DARK)
    val PRODUCTS: List<String> get() = EFFECTS + listOf(PACK, ALL_IN, STUDIO)

    /** Giá gợi ý khi chưa lấy được giá thật từ Google Play. */
    fun fallbackPrice(product: String) = when (product) { ALL_IN -> "129.000 ₫"; PACK -> "79.000 ₫"; STUDIO -> "49.000 ₫"; else -> "19.000 ₫" }

    /** Giá mua lẻ cả 8 nhân vật hiệu ứng, để so với Bộ Nguyên Tố. */
    const val EFFECTS_TOTAL = "152.000 ₫"

    private const val KEY = "owned_products"
    @Volatile private var cache: Set<String>? = null

    fun owned(ctx: Context): Set<String> =
        cache ?: (Prefs(ctx).sp.getStringSet(KEY, emptySet())?.toSet() ?: emptySet()).also { cache = it }

    private fun saveOwned(ctx: Context, set: Set<String>) {
        cache = set
        Prefs(ctx).sp.edit().putStringSet(KEY, set).apply()
    }

    fun owns(ctx: Context, heroId: String): Boolean {
        if (!isPaid(heroId)) return true
        val o = owned(ctx)
        if (heroId == Hero.CUSTOM) return STUDIO in o || ALL_IN in o
        return PACK in o || ALL_IN in o || (heroId == Hero.GRAVITY && ALL in o) || productOf(heroId) in o
    }

    /** Đã có cả 8 nhân vật hiệu ứng (qua gói hoặc mua lẻ đủ). */
    fun ownsAllEffects(ctx: Context) = Hero.ALL.filter { isPaid(it.id) }.all { owns(ctx, it.id) }

    /** Đã có hết: mọi nhân vật hiệu ứng + Xưởng. */
    fun ownsEverything(ctx: Context) = ownsAllEffects(ctx) && owns(ctx, Hero.CUSTOM)

    /** Có Bộ Nguyên Tố (hoặc đủ 8 nhân vật lẻ) thì Xưởng bán riêng 49k thay vì phải mua Trọn gói. */
    fun studioProduct(ctx: Context) = if (ownsAllEffects(ctx) && ALL_IN !in owned(ctx)) STUDIO else ALL_IN

    /** Nhân vật đang dùng; nhân vật chưa mua (hoặc đã hoàn tiền) thì quay về Măm. */
    fun currentHero(ctx: Context): Hero {
        val h = Hero.resolve(ctx, Prefs(ctx).hero)
        return if (owns(ctx, h.id)) h else Hero.ALL.first()
    }

    // ------------------------------------------------------------------ kết nối Google Play

    /** Trạng thái hiện cho màn cài đặt. */
    enum class State { CONNECTING, READY, UNAVAILABLE }

    interface Listener {
        /** Danh sách sở hữu, giá hoặc trạng thái thay đổi. */
        fun onStoreChanged()
        /** Thông báo ngắn cho người dùng (mua xong, đang chờ thanh toán, lỗi…). */
        fun onStoreMessage(msg: String)
    }

    class Session(context: Context, private val listener: Listener) : PurchasesUpdatedListener {
        private val ctx = context.applicationContext
        private val main = Handler(Looper.getMainLooper())
        var state = State.CONNECTING; private set
        private val details = HashMap<String, ProductDetails>()

        private val client: BillingClient = BillingClient.newBuilder(ctx)
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()

        fun start() {
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(r: BillingResult) {
                    main.post {
                        if (r.responseCode == BillingClient.BillingResponseCode.OK) {
                            state = State.READY
                            queryProducts(); refresh()
                        } else state = State.UNAVAILABLE
                        listener.onStoreChanged()
                    }
                }
                override fun onBillingServiceDisconnected() {
                    main.post { if (state != State.READY) { state = State.UNAVAILABLE; listener.onStoreChanged() } }
                }
            })
        }

        fun end() = runCatching { client.endConnection() }

        /** Giá thật trên Google Play (đúng tiền tệ của người dùng), hoặc giá gợi ý. */
        fun price(product: String): String =
            details[product]?.oneTimePurchaseOfferDetails?.formattedPrice ?: fallbackPrice(product)

        private fun queryProducts() {
            val list = PRODUCTS.map {
                QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build()
            }
            client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(list).build()) { r, result ->
                if (r.responseCode != BillingClient.BillingResponseCode.OK) return@queryProductDetailsAsync
                main.post {
                    result.productDetailsList.forEach { details[it.productId] = it }
                    listener.onStoreChanged()
                }
            }
        }

        /** Đối chiếu đồ đã mua với Google Play ("Khôi phục giao dịch"). */
        fun refresh(userAsked: Boolean = false) {
            if (state != State.READY) {
                if (userAsked) listener.onStoreMessage(unavailableMsg)
                return
            }
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { r, purchases ->
                if (r.responseCode != BillingClient.BillingResponseCode.OK) return@queryPurchasesAsync
                main.post {
                    val before = owned(ctx)
                    val now = HashSet<String>()
                    purchases.forEach { p -> if (p.purchaseState == Purchase.PurchaseState.PURCHASED) { now += p.products; acknowledge(p) } }
                    saveOwned(ctx, now)
                    listener.onStoreChanged()
                    if (userAsked) listener.onStoreMessage(if (now.isEmpty()) tr("Chưa có giao dịch nào để khôi phục") else trf("Đã khôi phục {0} gói ✓", now.size))
                    else if (now != before && (before - now).isNotEmpty()) listener.onStoreMessage(tr("Một số nhân vật đã được hoàn tiền nên bị khoá lại"))
                }
            }
        }

        fun buy(activity: Activity, product: String) {
            if (state != State.READY) return listener.onStoreMessage(unavailableMsg)
            val d = details[product] ?: return listener.onStoreMessage(tr("Google Play chưa có gói này. Thử lại sau nha 🙏"))
            val params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build()))
                .build()
            val r = client.launchBillingFlow(activity, params)
            if (r.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) refresh()
            else if (r.responseCode != BillingClient.BillingResponseCode.OK) listener.onStoreMessage(trf("Không mở được thanh toán ({0})", r.debugMessage.ifBlank { r.responseCode.toString() }))
        }

        override fun onPurchasesUpdated(r: BillingResult, purchases: MutableList<Purchase>?) {
            main.post {
                when (r.responseCode) {
                    BillingClient.BillingResponseCode.OK -> purchases?.forEach { handle(it) }
                    BillingClient.BillingResponseCode.USER_CANCELED -> {}
                    BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> refresh()
                    else -> listener.onStoreMessage(trf("Thanh toán chưa thành công 😕 ({0})", r.debugMessage.ifBlank { r.responseCode.toString() }))
                }
            }
        }

        private fun handle(p: Purchase) {
            when (p.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> {
                    saveOwned(ctx, owned(ctx) + p.products)
                    acknowledge(p)
                    listener.onStoreChanged()
                    listener.onStoreMessage(when {
                        ALL_IN in p.products -> tr("🎉 Đã mở Trọn gói: mọi nhân vật hiệu ứng + Xưởng!")
                        PACK in p.products -> tr("🎉 Đã mở cả Bộ Nguyên Tố: 8 nhân vật hiệu ứng!")
                        STUDIO in p.products -> tr("🎉 Đã mở khoá Xưởng nhân vật!")
                        else -> tr("🎉 Mua thành công! Nhân vật đã mở khoá")
                    })
                }
                Purchase.PurchaseState.PENDING ->
                    listener.onStoreMessage(tr("Đang chờ thanh toán ⏳ Thanh toán xong nhân vật sẽ tự mở khoá"))
                else -> {}
            }
        }

        /** Google tự hoàn tiền nếu không xác nhận trong 3 ngày. */
        private fun acknowledge(p: Purchase) {
            if (p.isAcknowledged || p.purchaseState != Purchase.PurchaseState.PURCHASED) return
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) {}
        }

        private val unavailableMsg = tr("Mua nhân vật cần cài Măm từ Google Play và đăng nhập tài khoản Google 🙏")
    }
}
