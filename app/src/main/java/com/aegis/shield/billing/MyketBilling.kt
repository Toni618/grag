package com.aegis.shield.billing

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.vending.billing.IInAppBillingService
import com.aegis.shield.data.Bus
import com.aegis.shield.service.GuardForegroundService
import org.json.JSONObject
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/** Myket in-app billing over the standard IInAppBillingService interface. */
object MyketBilling {
    private const val MARKET = "ir.mservices.market"
    private const val BIND = "ir.mservices.market.InAppBillingService.BIND"

    var launcher: ((IntentSender) -> Unit)? = null
    var priceMonth by mutableStateOf<String?>(null)
    var price3Month by mutableStateOf<String?>(null)
    var message by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)

    private var service: IInAppBillingService? = null
    private val main = Handler(Looper.getMainLooper())

    fun connect(ctx: Context, then: (() -> Unit)? = null) {
        if (service != null) { then?.invoke(); return }
        val conn = object : ServiceConnection {
            override fun onServiceConnected(n: ComponentName?, b: IBinder?) {
                service = IInAppBillingService.Stub.asInterface(b)
                then?.invoke()
            }
            override fun onServiceDisconnected(n: ComponentName?) { service = null }
        }
        val ok = try {
            ctx.applicationContext.bindService(Intent(BIND).setPackage(MARKET), conn, Context.BIND_AUTO_CREATE)
        } catch (e: Exception) { false }
        if (!ok) message = "مایکت روی این گوشی نصب نیست یا در دسترس نیست. اول مایکت را نصب کن و وارد حسابت شو."
    }

    fun loadPrice(ctx: Context) {
        val svc = service ?: return
        Thread {
            try {
                val b = Bundle()
                b.putStringArrayList("ITEM_ID_LIST", arrayListOf(LicenseConfig.SKU_MONTH, LicenseConfig.SKU_3MONTH))
                val r = svc.getSkuDetails(3, ctx.packageName, "inapp", b)
                if (r.getInt("RESPONSE_CODE", 6) == 0) {
                    val list = r.getStringArrayList("DETAILS_LIST")
                    if (list != null) for (row in list) {
                        val o = JSONObject(row)
                        val pr = o.optString("price", "")
                        if (pr.isBlank()) continue
                        when (o.optString("productId")) {
                            LicenseConfig.SKU_MONTH -> priceMonth = pr
                            LicenseConfig.SKU_3MONTH -> price3Month = pr
                        }
                    }
                }
            } catch (e: Exception) {
            }
        }.start()
    }

    fun buy(ctx: Context, sku: String) {
        val svc = service
        if (svc == null) { connect(ctx) { buy(ctx, sku) }; return }
        busy = true
        Thread {
            try {
                val r = svc.getBuyIntent(3, ctx.packageName, sku, "inapp", "grag")
                when (r.getInt("RESPONSE_CODE", 6)) {
                    0 -> {
                        val pi = r.getParcelable<PendingIntent>("BUY_INTENT")
                        if (pi != null) main.post { launcher?.invoke(pi.intentSender) }
                    }
                    7 -> restore(ctx)
                    else -> message = "پرداخت شروع نشد. دوباره تلاش کن."
                }
            } catch (e: Exception) {
                message = "ارتباط با مایکت برقرار نشد."
            }
            busy = false
        }.start()
    }

    fun onResult(ctx: Context, resultCode: Int, data: Intent?) {
        busy = false
        if (data == null) return
        val code = data.getIntExtra("RESPONSE_CODE", 6)
        val json = data.getStringExtra("INAPP_PURCHASE_DATA")
        val sig = data.getStringExtra("INAPP_DATA_SIGNATURE")
        if (resultCode == android.app.Activity.RESULT_OK && code == 0 && json != null && sig != null) {
            Thread { handlePurchase(ctx, json, sig) }.start()
        } else {
            message = "پرداخت انجام نشد."
        }
    }

    /** Re-checks purchases that were paid but not yet applied (app closed, reinstall...). */
    fun restore(ctx: Context) {
        val svc = service ?: return
        Thread {
            try {
                val r = svc.getPurchases(3, ctx.packageName, "inapp", null)
                if (r.getInt("RESPONSE_CODE", 6) == 0) {
                    val d = r.getStringArrayList("INAPP_PURCHASE_DATA_LIST") ?: arrayListOf()
                    val s = r.getStringArrayList("INAPP_DATA_SIGNATURE_LIST") ?: arrayListOf()
                    for (i in d.indices) if (i < s.size) handlePurchase(ctx, d[i], s[i])
                }
            } catch (e: Exception) {
            }
        }.start()
    }

    private fun handlePurchase(ctx: Context, json: String, sig: String) {
        if (LicenseConfig.RSA_KEY.startsWith("REPLACE")) { message = "کلید مایکت هنوز تنظیم نشده است."; return }
        if (!verify(json, sig)) { message = "امضای خرید معتبر نیست."; return }
        try {
            val o = JSONObject(json)
            val days = LicenseConfig.daysFor(o.optString("productId"))
            if (days == 0) return
            if (o.optInt("purchaseState", 0) != 0) return
            if (o.optString("packageName") != ctx.packageName) return
            val token = o.getString("purchaseToken")
            if (License.claimToken(ctx, token)) {
                License.extend(ctx, days)
                message = "اشتراک فعال شد ✅ (" + days + " روز)"
                Bus.tick = Bus.tick + 1
                main.post { GuardForegroundService.start(ctx) }
            }
            try { service?.consumePurchase(3, ctx.packageName, token) } catch (e: Exception) { }
        } catch (e: Exception) {
        }
    }

    private fun verify(data: String, sig: String): Boolean = try {
        val key = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.decode(LicenseConfig.RSA_KEY, Base64.DEFAULT)))
        val s = Signature.getInstance("SHA1withRSA")
        s.initVerify(key)
        s.update(data.toByteArray(Charsets.UTF_8))
        s.verify(Base64.decode(sig, Base64.DEFAULT))
    } catch (e: Exception) {
        false
    }
}
