package com.hy.hygen.ui.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import com.hy.hygen.hoyo.core.GameRole
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hy.hygen.HgApp
import com.hy.hygen.HgDep
import com.hy.hygen.hoyo.core.UserAccount
import com.hy.hygen.ui.LoginScreen
import kotlinx.coroutines.launch

private val avatarColors = listOf(
    Color(0xFF5B8DEF), Color(0xFF34A853), Color(0xFFF29900),
    Color(0xFFEA4335), Color(0xFF9B59B6), Color(0xFF00897B),
)

/** 设置：资料卡（未登录才可点击）/ 账号管理入口 / 关于；二级页：账号管理、登录。 */
@Composable
fun SettingsPage() {
    val ctx = LocalContext.current
    val dep = remember { HgApp.get(ctx) }
    val users by dep.repo.users.collectAsState()
    val selectedMid by dep.repo.selectedMid.collectAsState()
    val scope = rememberCoroutineScope()
    // 0 = 主页，1 = 账号管理，2 = 登录（持久化：完全退出后再进入也保持）
    var screen by rememberSaveable { mutableIntStateOf(com.hy.hygen.UiState.settingsScreen(ctx)) }
    LaunchedEffect(screen) { com.hy.hygen.UiState.setSettingsScreen(ctx, screen) }
    var loginFrom by rememberSaveable { mutableIntStateOf(1) }

    // 旧账号（或登录时未取到资料）：stoken 换 ltoken 后读资料，回填头像/昵称/UID
    LaunchedEffect(users.map { it.mid + it.avatar }.joinToString()) {
        for (u in users) {
            if (u.stoken.isNotBlank() && (u.avatar.isBlank() || u.mysUid.isBlank())) {
                var ltoken = u.ltoken
                if (ltoken.isBlank()) {
                    ltoken = runCatching { dep.passport.exchangeToken(u.stoken, u.mid, 2) }.getOrDefault("")
                }
                if (ltoken.isNotBlank()) {
                    val p = runCatching { dep.passport.profileByLtoken(ltoken, u.mid) }.getOrNull()
                    if (p != null) {
                        dep.repo.upsertUser(
                            u.copy(
                                ltoken = ltoken,
                                mysUid = p.uid.ifBlank { u.mysUid },
                                nickname = p.nickname.ifBlank { u.nickname },
                                avatar = p.avatar.ifBlank { u.avatar },
                            )
                        )
                    }
                }
            }
        }
    }

    val current = users.firstOrNull { it.mid == selectedMid } ?: users.firstOrNull()

    AnimatedContent(
        targetState = screen,
        transitionSpec = {
            if (targetState > initialState) {
                (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 8 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { -it / 10 })
            } else {
                (fadeIn(tween(220)) + slideInHorizontally(tween(240)) { -it / 8 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { it / 10 })
            }
        },
        label = "settings-pages",
    ) { s ->
        when (s) {
            1 -> AccountManagePage(
                users = users, selectedMid = selectedMid, current = current,
                onBack = { screen = 0 },
                onAdd = { loginFrom = 1; screen = 2 },
                onSelect = { u -> scope.launch { dep.repo.selectUser(u) } },
                onDelete = { u -> scope.launch { dep.repo.removeUser(u.mid) } },
            )
            2 -> LoginScreen(
                onBack = { screen = loginFrom },
                onDone = { screen = 1 },
            )
            else -> SettingsHome(
                current = current,
                accountCount = users.size,
                onLogin = { loginFrom = 0; screen = 2 },
                onOpenAccounts = { screen = 1 },
            )
        }
    }
}

@Composable
private fun SettingsHome(
    current: UserAccount?,
    accountCount: Int,
    onLogin: () -> Unit,
    onOpenAccounts: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Text("设置", fontSize = 24.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)

        // 资料卡：仅未登录时可点击（点击即登录）；右侧不再显示文字
        Card {
            Row(
                Modifier.fillMaxWidth()
                    .then(if (current == null) Modifier.clickable { onLogin() } else Modifier)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccountAvatar(current, 52, 17)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        current?.nickname ?: "未登录",
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        when {
                            current == null -> "点按这里用米游社登录"
                            current.mysUid.isNotBlank() -> "米游社 UID ${current.mysUid}"
                            else -> "mid ${current.mid}"
                        },
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 账号管理（设置项：点击进二级页）
        Card {
            Row(
                Modifier.fillMaxWidth().clickable { onOpenAccounts() }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("账号管理", fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        when {
                            current == null -> "未登录账号"
                            else -> "${current.nickname} · 共 $accountCount 个账号"
                        },
                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("关于", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("HYGen 0.1.0", fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface)
                Text("原神工具（分辨率 / 模组）· 本地构建 · GPL-3.0",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("登录层参考 HoYoGet-Next（GPL-3.0）",
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

/** 二级页：账号管理 —— 当前主账号（与资料卡同步）+ 已登录账号（切换/删除）+ 添加账号。 */
@Composable
private fun AccountManagePage(
    users: List<UserAccount>,
    selectedMid: String,
    current: UserAccount?,

    onBack: () -> Unit,
    onAdd: () -> Unit,
    onSelect: (UserAccount) -> Unit,
    onDelete: (UserAccount) -> Unit,
) {
    val ctx = LocalContext.current
    val dep = remember { HgApp.get(ctx) }
    var roles by remember { mutableStateOf<List<GameRole>?>(null) }
    var roleErr by remember { mutableStateOf("") }
    // 每个游戏独立：选中角色 / 展开状态（默认展开全部；点选后该游戏卡收起为单卡）
    val selectedByGame = remember { androidx.compose.runtime.mutableStateMapOf<String, String>() }
    val expandedByGame = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    // 账号列表同处理：默认展开全部账号，点选后收起为当前账号单卡（持久化）
    var accountsExpanded by remember { mutableStateOf(com.hy.hygen.UiState.accountsExpanded(ctx)) }
    LaunchedEffect(current?.mid, current?.stoken) {
        val u = current ?: run { roles = emptyList(); return@LaunchedEffect }
        if (u.stoken.isBlank()) { roles = emptyList(); return@LaunchedEffect }
        roles = null; roleErr = ""
        try {
            roles = dep.takumi.roles(u.stoken, u.mid)
        } catch (e: Exception) {
            roles = emptyList(); roleErr = e.message ?: "获取失败"
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹ 返回", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onBack() }.padding(6.dp))
            Spacer(Modifier.size(8.dp))
            Text("账号管理", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground)
        }

        // 当前主账号（同步资料卡头像等资料）
        Card {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                AccountAvatar(current, 52, 17)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("当前主账号", fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        current?.nickname ?: "未登录",
                        fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (current != null) {
                        Text(
                            if (current.mysUid.isNotBlank()) "UID ${current.mysUid} · mid ${current.mid}"
                            else "mid ${current.mid}",
                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 游戏账号：按游戏分开的多张卡片（原神 / 崩坏：星穹铁道 / 绝区零），各自独立选择与展开/收起
        val allRoles = roles
        val groupDefs = when {
            current == null || allRoles == null -> emptyList()
            else -> listOf(
                "原神" to "hk4e",
                "崩坏：星穹铁道" to "hkrpg",
                "绝区零" to "nap",
            ).map { (name, key) -> Triple(name, key, allRoles.filter { it.gameBiz.startsWith(key) }) }
                .filter { it.third.isNotEmpty() }
        }
        when {
            current == null -> Card {
                Text("未登录主账号", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp))
            }
            allRoles == null -> Card {
                Text("正在读取游戏账号…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp))
            }
            roleErr.isNotEmpty() -> Card {
                Text("读取失败：$roleErr", fontSize = 12.sp, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(14.dp))
            }
            groupDefs.isEmpty() -> Card {
                Text("主账号未绑定游戏角色", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp))
            }
            else -> groupDefs.forEach { (gname, gkey, glist) ->
                androidx.compose.runtime.key(gkey) {
                    val selectedUid = selectedByGame[gkey] ?: com.hy.hygen.UiState.selectedRole(ctx, gkey)
                    // 展开态：内存 > 持久化 > 首次默认（未选过 = 选择卡片/展开；已选过 = 展示卡片/收起）
                    val expanded = expandedByGame[gkey]
                        ?: com.hy.hygen.UiState.roleExpanded(ctx, gkey)
                        ?: selectedUid.isBlank()
                    val chosen = glist.firstOrNull { it.uid == selectedUid }   // null = 未选择角色
                    Card {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("$gname · ${glist.size}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            androidx.compose.animation.AnimatedContent(
                                targetState = expanded,
                                transitionSpec = {
                                    (fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 10 }) togetherWith
                                            fadeOut(tween(140))
                                },
                                label = "role-group-$gkey",
                            ) { exp ->
                                if (exp) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        // 第一张：未选择角色卡（选择后收起为「未选择角色」展示卡）
                                        run {
                                            val selected = chosen == null
                                            val bg by androidx.compose.animation.animateColorAsState(
                                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                animationSpec = tween(220), label = "role-bg",
                                            )
                                            Row(
                                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                                    .background(bg)
                                                    .clickable {
                                                        selectedByGame[gkey] = ""
                                                        com.hy.hygen.UiState.setSelectedRole(ctx, gkey, "")
                                                        expandedByGame[gkey] = false
                                                        com.hy.hygen.UiState.setRoleExpanded(ctx, gkey, false)
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text("未选择角色", fontSize = 14.sp,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = MaterialTheme.colorScheme.onSurface)
                                                    Text("不指定该游戏的当前角色",
                                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                if (selected) {
                                                    Text("当前", fontSize = 10.sp,
                                                        color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                        glist.forEach { r ->
                                            val selected = r.uid == chosen?.uid
                                            val bg by androidx.compose.animation.animateColorAsState(
                                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                                animationSpec = tween(220), label = "role-bg",
                                            )
                                            Row(
                                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                                    .background(bg)
                                                    .clickable {
                                                        selectedByGame[gkey] = r.uid
                                                        com.hy.hygen.UiState.setSelectedRole(ctx, gkey, r.uid)
                                                        expandedByGame[gkey] = false
                                                        com.hy.hygen.UiState.setRoleExpanded(ctx, gkey, false)
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(r.nickname, fontSize = 14.sp,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = MaterialTheme.colorScheme.onSurface)
                                                    Text(
                                                        "UID ${r.uid} · 等级 ${r.level.ifBlank { "?" }} · ${r.regionName.ifBlank { r.region }}",
                                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                if (selected) {
                                                    Text("当前", fontSize = 10.sp,
                                                        color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(chosen?.nickname ?: "未选择角色", fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface)
                                            Text(
                                                if (chosen != null) "UID ${chosen.uid} · 等级 ${chosen.level.ifBlank { "?" }} · ${chosen.regionName.ifBlank { chosen.region }}"
                                                else "不指定该游戏的当前角色",
                                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text("选择角色", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.clip(RoundedCornerShape(999.dp))
                                                .clickable {
                                                    expandedByGame[gkey] = true
                                                    com.hy.hygen.UiState.setRoleExpanded(ctx, gkey, true)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 已登录账号
        Card {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("登录账号", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Box(
                        Modifier.clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { onAdd() }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Text("添加账号", fontSize = 12.sp, color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
                if (users.isEmpty()) {
                    Text("还没有账号。点「添加账号」用米游社登录（扫码 / 短信 / 密码 / Cookie）。",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    val chosenUser = users.firstOrNull { it.mid == selectedMid } ?: users.first()
                    androidx.compose.animation.AnimatedContent(
                        targetState = accountsExpanded,
                        transitionSpec = {
                            (fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 10 }) togetherWith
                                    fadeOut(tween(140))
                        },
                        label = "accounts-expand",
                    ) { exp ->
                        if (exp) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                users.forEach { u ->
                                    val selected = u.mid == chosenUser.mid
                                    Row(
                                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                onSelect(u); accountsExpanded = false
                                                com.hy.hygen.UiState.setAccountsExpanded(ctx, false)
                                            }
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AccountAvatar(u, 44, 14)
                                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                            Text(u.nickname, fontSize = 15.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                                            Text(
                                                if (u.mysUid.isNotBlank()) "UID ${u.mysUid}" else "mid ${u.mid}",
                                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (selected) {
                                            Text("当前", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                        }
                                        Text("删除", fontSize = 11.sp, color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.clickable { onDelete(u) }.padding(start = 10.dp))
                                    }
                                }
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AccountAvatar(chosenUser, 44, 14)
                                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                    Text(chosenUser.nickname, fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface)
                                    Text(
                                        if (chosenUser.mysUid.isNotBlank()) "UID ${chosenUser.mysUid}" else "mid ${chosenUser.mid}",
                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("选择账号", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            accountsExpanded = true
                                            com.hy.hygen.UiState.setAccountsExpanded(ctx, true)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

/** 头像：优先米游社头像 URL（Coil 加载），失败/为空时回退首字色块。 */
@Composable
private fun AccountAvatar(u: UserAccount?, size: Int, radius: Int) {
    val shape = RoundedCornerShape(radius.dp)
    Box(
        Modifier.size(size.dp).clip(shape)
            .background(
                avatarColors[((u?.mid?.hashCode() ?: 0) and 0x7fffffff) % avatarColors.size]
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            (u?.nickname ?: "?").take(1),
            color = Color.White,
            fontSize = (size * 0.4f).sp,
            fontWeight = FontWeight.Bold,
        )
        val url = u?.avatar?.takeIf { it.isNotBlank() }
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size.dp).clip(shape),
            )
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface),
    ) { content() }
}
