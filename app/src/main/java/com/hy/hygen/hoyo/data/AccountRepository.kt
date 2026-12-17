package com.hy.hygen.hoyo.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import com.hy.hygen.hoyo.core.GameRole
import com.hy.hygen.hoyo.core.PrefKeys
import com.hy.hygen.hoyo.core.Prefs
import com.hy.hygen.hoyo.core.UserAccount
import org.json.JSONArray
import org.json.JSONObject

/**
 * 账号仓库。存储结构逐字沿用原版：
 *  userList        = { mid: { stoken, mysuid, nickname, ... } }
 *  gameAccountList = [ { gamebiz, uid, nickname, gametype, gamelevel, region, regionname } ]
 */
class AccountRepository(private val prefs: Prefs, private val scope: CoroutineScope) {

    private val _users = MutableStateFlow<List<UserAccount>>(emptyList())
    val users: StateFlow<List<UserAccount>> = _users.asStateFlow()

    private val _roles = MutableStateFlow<List<GameRole>>(emptyList())
    val roles: StateFlow<List<GameRole>> = _roles.asStateFlow()

    private val _selectedMid = MutableStateFlow("x")
    val selectedMid: StateFlow<String> = _selectedMid.asStateFlow()

    private val _selectedStoken = MutableStateFlow("x")
    val selectedStoken: StateFlow<String> = _selectedStoken.asStateFlow()

    init {
        scope.launch {
            _users.value = parseUsers(prefs.get(PrefKeys.userList))
            _roles.value = GameRole.listFromJson(prefs.get(PrefKeys.gameAccountList))
            _selectedMid.value = prefs.get(PrefKeys.mid)
            _selectedStoken.value = prefs.get(PrefKeys.stoken)
        }
    }

    private fun parseUsers(raw: String): List<UserAccount> = try {
        val o = JSONObject(raw)
        o.keys().asSequence().mapNotNull { k -> o.optJSONObject(k)?.let { UserAccount.fromJson(k, it) } }.toList()
    } catch (_: Exception) {
        emptyList()
    }

    suspend fun refresh() {
        _users.value = parseUsers(prefs.get(PrefKeys.userList))
        _roles.value = GameRole.listFromJson(prefs.get(PrefKeys.gameAccountList))
        _selectedMid.value = prefs.get(PrefKeys.mid)
        _selectedStoken.value = prefs.get(PrefKeys.stoken)
    }

    suspend fun upsertUser(user: UserAccount) {
        val map = try { JSONObject(prefs.get(PrefKeys.userList)) } catch (_: Exception) { JSONObject() }
        map.put(user.mid, user.toJson())
        prefs.setNow(PrefKeys.userList, map.toString())
        _users.value = parseUsers(map.toString())
    }

    suspend fun removeUser(mid: String) {
        val map = try { JSONObject(prefs.get(PrefKeys.userList)) } catch (_: Exception) { JSONObject() }
        map.remove(mid)
        prefs.setNow(PrefKeys.userList, map.toString())
        _users.value = parseUsers(map.toString())
        if (_selectedMid.value == mid) {
            val next = _users.value.firstOrNull()
            if (next != null) selectUser(next) else {
                prefs.setNow(PrefKeys.mid, "x")
                prefs.setNow(PrefKeys.stoken, "x")
                _selectedMid.value = "x"
                _selectedStoken.value = "x"
            }
        }
    }

    suspend fun selectUser(user: UserAccount) {
        prefs.setNow(PrefKeys.mid, user.mid)
        prefs.setNow(PrefKeys.stoken, user.stoken)
        _selectedMid.value = user.mid
        _selectedStoken.value = user.stoken
    }

    fun userOf(mid: String): UserAccount? = _users.value.firstOrNull { it.mid == mid }

    suspend fun setRoles(list: List<GameRole>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.setNow(PrefKeys.gameAccountList, arr.toString())
        _roles.value = list
    }

    /** 原版 genAuthKey 之后把命中次数 +1，用于首页“已为你获取 N 次链接”的赞助提示。 */
    suspend fun incrementGetUrlCount() {
        val n = prefs.get(PrefKeys.getUrlCount)
        prefs.setNow(PrefKeys.getUrlCount, n + 1)
    }
}
