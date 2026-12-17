package com.hy.hygen.ui.pages

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.hy.hygen.HgApp
import com.hy.hygen.HgDep
import com.hy.hygen.UiState
import com.hy.hygen.hoyo.core.GameRole
import com.hy.hygen.hoyo.core.UserAccount
import com.hy.hygen.hoyo.net.GenshinRecordApi
import org.json.JSONArray
import org.json.JSONObject

/**
 * 米游社页：单张「原神」卡片 → 点击进入原神战绩二级页
 * （数据源：米游社原神战绩接口 index / character/list / dailyNote）。
 */
@Composable
fun MiyoushePage() {
    val ctx = LocalContext.current
    val dep = remember { HgApp.get(ctx) }
    val users by dep.repo.users.collectAsState()
    val selectedMid by dep.repo.selectedMid.collectAsState()
    val current = users.firstOrNull { it.mid == selectedMid } ?: users.firstOrNull()

    var screen by rememberSaveable { mutableIntStateOf(UiState.miyousheScreen(ctx)) }
    LaunchedEffect(screen) { UiState.setMiyousheScreen(ctx, screen) }

    var roles by remember { mutableStateOf<List<GameRole>?>(null) }
    var rolesErr by remember { mutableStateOf("") }
    LaunchedEffect(current?.mid, current?.stoken) {
        val u = current ?: run { roles = emptyList(); rolesErr = ""; return@LaunchedEffect }
        if (u.stoken.isBlank()) { roles = emptyList(); rolesErr = "未登录"; return@LaunchedEffect }
        roles = null; rolesErr = ""
        try {
            roles = dep.takumi.roles(u.stoken, u.mid)
        } catch (e: Exception) {
            roles = emptyList(); rolesErr = e.message ?: "获取角色失败"
        }
    }
    val genshin = roles.orEmpty().filter { it.gameBiz.startsWith("hk4e") }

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
        label = "miyoushe-pages",
    ) { s ->
        if (s == 1) {
            GenshinPage(dep = dep, current = current, genshin = genshin, onBack = { screen = 0 })
        } else {
            MiyousheHome(
                current = current, genshin = genshin, rolesLoading = roles == null,
                rolesErr = rolesErr, onOpenGenshin = { screen = 1 },
            )
        }
    }
}

@Composable
private fun MiyousheHome(
    current: UserAccount?,
    genshin: List<GameRole>,
    rolesLoading: Boolean,
    rolesErr: String,
    onOpenGenshin: () -> Unit,
) {
    val ctx = LocalContext.current
    val selectedUid = UiState.selectedRole(ctx, "hk4e")
    val chosen = genshin.firstOrNull { it.uid == selectedUid }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Text("米游社", fontSize = 24.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground)

        Card {
            Row(
                Modifier.fillMaxWidth().clickable { onOpenGenshin() }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF4A7CC7)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("原", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("原神", fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        when {
                            current == null -> "未登录主账号"
                            rolesLoading -> "正在读取原神账号…"
                            rolesErr.isNotEmpty() -> "读取失败：$rolesErr"
                            chosen != null -> "当前角色：${chosen.nickname} · UID ${chosen.uid}"
                            genshin.isEmpty() -> "主账号未绑定原神角色"
                            else -> "未选择角色 · 共 ${genshin.size} 个原神角色"
                        },
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text("›", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

/** 原神战绩页（米游社同款）：概览 / 我的角色 / 实时便笺 / 世界探索。 */
@Composable
private fun GenshinPage(
    dep: HgDep,
    current: UserAccount?,
    genshin: List<GameRole>,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val selectedUid = UiState.selectedRole(ctx, "hk4e")
    val chosen = genshin.firstOrNull { it.uid == selectedUid }

    var index by remember { mutableStateOf<JSONObject?>(null) }
    var chars by remember { mutableStateOf<JSONObject?>(null) }
    var daily by remember { mutableStateOf<JSONObject?>(null) }
    var err by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var selAvatarId by remember { mutableStateOf<Int>(0) }
    var needGt by remember { mutableStateOf(false) }
    var gtShow by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }

    LaunchedEffect(chosen?.uid, chosen?.region, current?.mid, reload) {
        val u = current ?: run { err = "未登录主账号"; return@LaunchedEffect }
        val r = chosen ?: run { err = "" ; return@LaunchedEffect }
        loading = true; err = ""; index = null; chars = null; daily = null; needGt = false
        try {
            index = GenshinRecordApi.index(u, dep.prefs, r)
            runCatching { daily = GenshinRecordApi.dailyNote(u, dep.prefs, r) }
            runCatching { chars = GenshinRecordApi.characters(u, dep.prefs, r) }
        } catch (e: Exception) {
            err = e.message ?: "获取战绩失败"
            if (e is GenshinRecordApi.ApiException && e.code == 1034) needGt = true
        }
        loading = false
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹ 返回", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { onBack() }.padding(6.dp))
            Spacer(Modifier.size(8.dp))
            Text("原神战绩", fontSize = 20.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground)
        }

        when {
            current == null -> Card { HintBox("未登录，请到「设置」登录米游社账号") }
            chosen == null && err.isEmpty() -> Card { HintBox("未选择原神角色：到「设置 → 账号管理 → 游戏账号」选择当前原神角色") }
            loading -> Card { HintBox("正在获取原神战绩…") }
            err.isNotEmpty() -> Card {
                Column(Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("获取失败：$err", fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (needGt) {
                        Box(
                            Modifier.clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.primary)
                                .clickable { gtShow = true }
                                .padding(horizontal = 20.dp, vertical = 9.dp),
                        ) {
                            Text("去验证", fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }
            index == null -> Card { HintBox("暂无数据") }
            else -> {
                val ch = chosen!!
                val idx = index!!
                val role = idx.optJSONObject("role")
                val stats = idx.optJSONObject("stats") ?: JSONObject()

                // 头部：旅行者信息
                Card {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(46.dp).clip(CircleShape).background(Color(0xFF5B8DEF)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text((role?.optString("nickname") ?: ch.nickname).take(1),
                                color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            val face = role?.optString("avatar_icon")?.ifBlank { null }
                            if (face != null) AsyncImage(
                                model = face, contentDescription = null, contentScale = ContentScale.Crop,
                                modifier = Modifier.size(46.dp).clip(CircleShape),
                            )
                        }
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(role?.optString("nickname")?.ifBlank { ch.nickname } ?: ch.nickname,
                                fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                "冒险等阶 ${role?.optString("level")?.ifBlank { ch.level.ifBlank { "?" } } ?: "?"} · UID ${ch.uid}",
                                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("服务器 ${ch.regionName.ifBlank { ch.region }}",
                                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // 数据概览
                Card {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("数据概览", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Stat("活跃天数", stats.optString("active_day_number", "-"))
                            Stat("获得角色数", stats.optString("avatar_number", "-"))
                            Stat("成就", stats.optString("achievement_number", "-"))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Stat("深境螺旋", stats.optString("spiral_abyss", "-").ifBlank { "-" })
                            Stat("幻想真境剧诗", stats.optJSONObject("role_combat")
                                ?.let { it.optString("stat").ifBlank { it.optString("difficulty") } }?.ifBlank { "-" } ?: "-")
                            Stat("满好感角色", stats.optString("avatar_fetter", "-"))
                        }
                    }
                }

                // 我的角色（头像列表 + 选中详情）
                val avatars = idx.optJSONArray("avatars") ?: JSONArray()
                if (avatars.length() > 0) {
                    val avatarList = (0 until avatars.length()).mapNotNull { avatars.optJSONObject(it) }
                    val sel = avatarList.firstOrNull { it.optInt("id") == selAvatarId } ?: avatarList.first()
                    val detail = findCharDetail(chars, sel.optInt("id"))

                    Card {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("我的角色（${avatarList.size}）", fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                avatarList.forEach { a ->
                                    val id = a.optInt("id")
                                    val picked = id == sel.optInt("id")
                                    Box(
                                        Modifier.size(50.dp).clip(RoundedCornerShape(15.dp))
                                            .background(
                                                if (picked) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                            )
                                            .clickable { selAvatarId = id },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(a.optString("name", "?").take(1),
                                            fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface)
                                        val img = a.optString("image").ifBlank { null }
                                        if (img != null) AsyncImage(
                                            model = img, contentDescription = a.optString("name"),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(50.dp).clip(RoundedCornerShape(15.dp)),
                                        )
                                    }
                                }
                            }
                            // 选中角色详情（来自 character/list）
                            if (detail != null) {
                                val weapon = detail.optJSONObject("weapon")
                                val name = detail.optString("name")
                                val level = detail.optInt("level")
                                val active = detail.optJSONArray("constellations")?.let { c ->
                                    (0 until c.length()).count { c.optJSONObject(it)?.optBoolean("is_actived") == true }
                                } ?: 0
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(name, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface)
                                        Spacer(Modifier.size(8.dp))
                                        Text("Lv.$level · 命之座 $active", fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (weapon != null) {
                                        Text(
                                            "武器：${weapon.optString("name")} Lv.${weapon.optInt("level")}",
                                            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val relics = detail.optJSONArray("relics")
                                    if (relics != null && relics.length() > 0) {
                                        Text(
                                            "圣遗物：" + (0 until relics.length()).joinToString(" / ") { i ->
                                                relics.optJSONObject(i)?.optString("name").orEmpty()
                                            },
                                            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    val skills = detail.optJSONArray("skills")
                                    if (skills != null && skills.length() > 0) {
                                        Text(
                                            "天赋：" + (0 until skills.length()).joinToString(" ") { i ->
                                                val s = skills.optJSONObject(i)
                                                "${s?.optString("name").orEmpty()} ${s?.optInt("level") ?: 0}"
                                            },
                                            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            } else if (chars != null) {
                                Text("角色详情未获取到（可切换角色重试）", fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else if (chars == null) {
                    Card { HintBox("角色列表：接口暂未返回或加载中") }
                }

                // 实时便笺
                val dn = daily?.optJSONObject("data") ?: daily
                if (dn != null) {
                    Card {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("实时便笺", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Stat("原粹树脂", "${dn.optInt("current_resin")}/${dn.optInt("max_resin")}")
                                Stat("每日委托", "${dn.optInt("finished_task_num")}/${dn.optInt("total_task_num")}")
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Stat("探索派遣", "${dn.optInt("current_expedition_num")}/${dn.optInt("max_expedition_num")}")
                                Stat("洞天财瓮", "${dn.optInt("current_home_coin")}/${dn.optInt("max_home_coin")}")
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Stat("周本减半", "${dn.optInt("remain_resin_discount_num")}/${dn.optInt("resin_discount_num_limit")}")
                                Stat("", "")
                            }
                        }
                    }
                }

                // 世界探索
                val explore = idx.optJSONArray("world_explore")
                if (explore != null && explore.length() > 0) {
                    Card {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("世界探索", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val list = (0 until explore.length()).mapNotNull { explore.optJSONObject(it) }
                                .sortedByDescending { it.optDouble("exploration_percentage", 0.0) }
                            list.take(8).forEach { w ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(w.optString("name"), fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f))
                                    Text("${w.optDouble("exploration_percentage", 0.0).toInt()}%",
                                        fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(96.dp))
    }

    if (gtShow && current != null) {
        com.hy.hygen.ui.GtVerifyDialog(
            dep = dep, u = current,
            path = "/app/genshin/api/index", trace = "",
            onVerified = { gtShow = false; reload++ },
            onDismiss = { gtShow = false },
        )
    }
}

private fun findCharDetail(chars: JSONObject?, id: Int): JSONObject? {
    val data = chars?.optJSONObject("data") ?: chars ?: return null
    val list = data.optJSONArray("list") ?: return null
    for (i in 0 until list.length()) {
        val o = list.optJSONObject(i) ?: continue
        if (o.optInt("id") == id) return o
    }
    return null
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HintBox(t: String) {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(t, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surface),
    ) { content() }
}
