package com.hy.hygen

import android.content.Context
import com.hy.hygen.hoyo.core.Prefs
import com.hy.hygen.hoyo.data.AccountRepository
import com.hy.hygen.hoyo.net.PassportApi
import com.hy.hygen.hoyo.net.TakumiApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 极简依赖容器：账号/登录相关（移植自 HoYoGet-Next 的登录层）。 */
class HgDep(app: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = Prefs(app, scope)
    val repo = AccountRepository(prefs, scope)
    val passport = PassportApi(app, prefs)
    val takumi = TakumiApi(prefs)
}

object HgApp {
    @Volatile private var dep: HgDep? = null
    fun get(ctx: Context): HgDep = dep ?: synchronized(this) {
        dep ?: HgDep(ctx.applicationContext).also { dep = it }
    }
}
