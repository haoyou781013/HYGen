package com.hy.hygen

import android.content.Context

/** 界面状态持久化（完全退出 App 后再进入，恢复上次所在页/tab 与选中账号）。 */
object UiState {
    private const val NAME = "hygen_ui"
    private fun sp(ctx: Context) = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)
    fun tab(ctx: Context): Int = sp(ctx).getInt("tab", 0)
    fun setTab(ctx: Context, v: Int) = sp(ctx).edit().putInt("tab", v).apply()
    fun settingsScreen(ctx: Context): Int = sp(ctx).getInt("settings_screen", 0)
    fun setSettingsScreen(ctx: Context, v: Int) = sp(ctx).edit().putInt("settings_screen", v).apply()
    fun miyousheScreen(ctx: Context): Int = sp(ctx).getInt("miyoushe_screen", 0)
    fun setMiyousheScreen(ctx: Context, v: Int) = sp(ctx).edit().putInt("miyoushe_screen", v).apply()

    /** 每个游戏各自选中的角色（game: hk4e / hkrpg / nap）。 */
    fun selectedRole(ctx: Context, game: String): String =
        sp(ctx).getString("selected_role_$game", "") ?: ""
    fun setSelectedRole(ctx: Context, game: String, v: String) =
        sp(ctx).edit().putString("selected_role_$game", v).apply()

    /** 该游戏卡是否展开（null=从未设置：由是否已选角色决定——未选=选择卡片，已选=展示卡片）。 */
    fun roleExpanded(ctx: Context, game: String): Boolean? {
        val p = sp(ctx)
        val k = "role_expanded_$game"
        return if (p.contains(k)) p.getBoolean(k, true) else null
    }
    fun setRoleExpanded(ctx: Context, game: String, v: Boolean) =
        sp(ctx).edit().putBoolean("role_expanded_$game", v).apply()

    /** 登录账号列表是否展开。 */
    fun accountsExpanded(ctx: Context): Boolean = sp(ctx).getBoolean("accounts_expanded", true)
    fun setAccountsExpanded(ctx: Context, v: Boolean) =
        sp(ctx).edit().putBoolean("accounts_expanded", v).apply()
}
