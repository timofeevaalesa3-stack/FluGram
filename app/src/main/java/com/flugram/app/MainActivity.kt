package com.flugram.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val Navy = Color(0xFF111D2A)
private val Panel = Color(0xFF1D2B3A)
private val Panel2 = Color(0xFF263747)
private val Accent = Color(0xFF229ED9)
private val TextMain = Color(0xFFF4F7FA)
private val TextMuted = Color(0xFF8D9AA8)
private val Gold = Color(0xFFFFC247)
private data class Gift(val id: String, val title: String, val price: Int, val emoji: String, val collectible: Boolean = false)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { FluGramApp() } }
}

@Composable
private fun FluGramApp() {
    var page by remember { mutableStateOf("welcome") }
    var username by remember { mutableStateOf("") }
    var isRegistration by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var token by remember { mutableStateOf<String?>(null) }
    var userId by remember { mutableStateOf<String?>(null) }
    var phoneVisible by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val authPrefs = remember { context.getSharedPreferences("flugram_auth", android.content.Context.MODE_PRIVATE) }
    var status by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("Русский") }
    var selectedGift by remember { mutableStateOf<Gift?>(null) }
    var showRecipients by remember { mutableStateOf(false) }
    var recipientUsername by remember { mutableStateOf("") }
    var balance by remember { mutableLongStateOf(0L) }
    var verified by remember { mutableStateOf(false) }
    var giftMessage by remember { mutableStateOf("") }
    var activeConversationId by remember { mutableStateOf("") }
    var activeChatName by remember { mutableStateOf("") }
    var showBuyNotice by remember { mutableStateOf(false) }
    var profileTab by remember { mutableStateOf("all") }
    val owned = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    val api = remember { FluGramApi() }
    val ru = language == "Русский"
    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Navy, surface = Panel, onBackground = TextMain, onSurface = TextMain)) {
        LaunchedEffect(Unit) {
            val saved = authPrefs.getString("refresh_token", null)
            if (!saved.isNullOrBlank()) {
                val restored = api.restoreSession(saved)
                if (restored.accessToken != null) {
                    token = restored.accessToken
                    userId = restored.userId
                    username = restored.username.orEmpty()
                    authPrefs.edit().putString("refresh_token", restored.refreshToken).apply()
                    page = "home"
                } else authPrefs.edit().clear().apply()
            }
        }
        LaunchedEffect(token, userId) {
            val currentToken = token
            val currentUserId = userId
            if (currentToken != null && currentUserId != null) {
                val profile = api.getProfile(currentToken, currentUserId)
                if (profile != null) {
                    balance = profile.optLong("stars", 0L)
                    verified = profile.optBoolean("is_verified", false)
                    val savedGifts = api.getOwnedGiftIds(currentToken, currentUserId)
                    owned.clear()
                    owned.addAll(savedGifts)
                    if (profile.optBoolean("is_banned", false)) {
                        status = if (ru) "Аккаунт заблокирован." else "Account is banned."
                        token = null
                        userId = null
                        authPrefs.edit().clear().apply()
                        page = "welcome"
                    }
                }
            }
        }
        when (page) {
            "welcome", "auth" -> AuthScreen(
                ru = ru, username = username, onUsername = { username = it },
                password = password, onPassword = { password = it },
                isRegistration = isRegistration, onModeChange = { isRegistration = it; status = "" },
                status = status,
                onContinue = {
                    scope.launch {
                        status = if (ru) "Подключаемся…" else "Connecting…"
                        val result = if (isRegistration) api.registerUsername(username, password) else api.signIn(username, password)
                        token = result.accessToken
                        userId = result.userId
                        if (result.username != null) username = result.username
                        status = result.message
                        if (result.accessToken != null && result.refreshToken != null) {
                            authPrefs.edit().putString("refresh_token", result.refreshToken).apply()
                            page = "home"
                        }
                    }
                }
            )
            "home" -> HomeScreen(ru, { page = it }, {
                token = null; userId = null; username = ""; password = ""
                authPrefs.edit().clear().apply()
                page = "welcome"
            })
            "settings" -> SettingsScreen(
                ru = ru, language = language, onLanguage = { language = it },
                phoneVisible = false, onPhoneVisibility = { },
                status = status, onBack = { page = "home" }
            )
            "gifts" -> GiftsScreen(ru, balance, onBack = { page = "home" }, onGift = { selectedGift = it })
            "search" -> UserSearchScreen(ru, token, api, onBack = { page = "home" }, onOpen = { name, id -> activeChatName = name; activeConversationId = id; page = "chat" })
            "chat" -> ChatScreen(ru, token, userId, activeConversationId, activeChatName, api, onBack = { page = "search" })
            "profile" -> ProfileScreen(ru, username, verified, balance, owned, profileTab, { profileTab = it }, { page = "gifts" }) { page = "home" }
            else -> HomeScreen(ru, { page = it }, { page = "welcome" })
        }
        selectedGift?.let { gift ->
            AlertDialog(onDismissRequest = { selectedGift = null }, containerColor = Panel,
                title = { Text(gift.title, color = TextMain, fontWeight = FontWeight.Bold) },
                text = { Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(gift.emoji, style = MaterialTheme.typography.displayLarge)
                    Text("⭐ ${gift.price}", color = Gold, fontWeight = FontWeight.Bold)
                    Text(if (ru) "Баланс: ⭐ $balance" else "Balance: ⭐ $balance", color = TextMuted)
                    if (balance < gift.price) Text(if (ru) "Недостаточно звёзд" else "Not enough Stars", color = Color(0xFFFF7777))
                } },
                confirmButton = { TextButton(enabled = balance >= gift.price, onClick = { recipientUsername = ""; showRecipients = true }) { Text(if (ru) "Подарить" else "Send") } },
                dismissButton = { TextButton(enabled = balance >= gift.price, onClick = {
                    scope.launch {
                        val t = token
                        val result = if (t == null) null else api.buyGift(t, gift.id)
                        if (result?.optBoolean("success", false) == true) {
                            balance = result.optLong("balance", balance - gift.price)
                            owned.add(gift.id)
                            giftMessage = if (ru) "Подарок куплен и добавлен в профиль." else "Gift purchased and added to your profile."
                            showBuyNotice = true
                        } else {
                            giftMessage = if (ru) "Покупка не прошла. Проверь баланс и подключение." else "Purchase failed. Check your balance and connection."
                            showBuyNotice = true
                        }
                        selectedGift = null
                    }
                }) { Text(if (ru) "Купить себе" else "Buy for myself") } })
        }
        if (showRecipients) AlertDialog(onDismissRequest = { showRecipients = false; selectedGift = null }, containerColor = Panel,
            title = { Text(if (ru) "Кому отправить подарок?" else "Send gift to", color = TextMain) },
            text = { Column {
                Text(if (ru) "Введите точный @username получателя" else "Enter the recipient's exact @username", color = TextMuted)
                OutlinedTextField(value = recipientUsername, onValueChange = { recipientUsername = it.removePrefix("@").filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(32) }, label = { Text("@username") }, singleLine = true)
                Text(if (ru) "Стоимость: ⭐ ${selectedGift?.price ?: 0}" else "Price: ⭐ ${selectedGift?.price ?: 0}", color = Gold, modifier = Modifier.padding(top = 8.dp))
            } },
            confirmButton = { TextButton(enabled = recipientUsername.length >= 5 && selectedGift != null, onClick = {
                val gift = selectedGift
                val t = token
                if (gift != null && t != null) scope.launch {
                    val result = api.sendGift(t, gift.id, recipientUsername)
                    if (result?.optBoolean("success", false) == true) {
                        balance = result.optLong("balance", balance - gift.price)
                        giftMessage = if (ru) "Подарок отправлен пользователю @${recipientUsername}." else "Gift sent to @${recipientUsername}."
                    } else giftMessage = if (ru) "Не удалось отправить. Проверь юзернейм и баланс." else "Could not send. Check username and balance."
                    showRecipients = false
                    selectedGift = null
                    showBuyNotice = true
                }
            }) { Text(if (ru) "Отправить" else "Send") } },
            dismissButton = { TextButton(onClick = { showRecipients = false; selectedGift = null }) { Text(if (ru) "Отмена" else "Cancel") } })
        if (showBuyNotice) AlertDialog(onDismissRequest = { showBuyNotice = false }, containerColor = Panel,
            title = { Text(if (ru) "Готово" else "Done", color = TextMain) },
            text = { Text(giftMessage, color = TextMuted) },
            confirmButton = { TextButton(onClick = { showBuyNotice = false; if (giftMessage.contains("куплен") || giftMessage.contains("purchased")) page = "profile" }) { Text(if (ru) "Закрыть" else "Close") } })
    }
}
@Composable private fun AppLogo(modifier: Modifier = Modifier) { Image(painterResource(R.drawable.flugram_avatar), contentDescription = "FluGram", modifier = modifier.clip(RoundedCornerShape(18.dp))) }
@Composable private fun AuthScreen(
    ru: Boolean, username: String, onUsername: (String) -> Unit,
    password: String, onPassword: (String) -> Unit,
    isRegistration: Boolean, onModeChange: (Boolean) -> Unit,
    status: String, onContinue: () -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Navy).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        AppLogo(Modifier.size(104.dp))
        Spacer(Modifier.height(16.dp))
        Text("FluGram", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = TextMain)
        Text(if (ru) "Общение без лишнего шума" else "Messaging without the noise", color = TextMuted)
        Spacer(Modifier.height(30.dp))
        Text(if (ru) { if (isRegistration) "Создать аккаунт" else "Войти в FluGram" }
            else { if (isRegistration) "Create account" else "Sign in to FluGram" },
            color = TextMain, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(value = username,
            onValueChange = { onUsername(it.removePrefix("@").filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(32)) },
            label = { Text(if (ru) "Юзернейм" else "Username") },
            placeholder = { Text("@Sedov5") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(value = password, onValueChange = onPassword,
            label = { Text(if (ru) "Пароль" else "Password") }, singleLine = true,
            visualTransformation = if (visible) androidx.compose.ui.text.input.VisualTransformation.None
                else androidx.compose.ui.text.input.PasswordVisualTransformation(),
            trailingIcon = { TextButton(onClick = { visible = !visible }) { Text(if (visible) "Скрыть" else "Показать") } },
            modifier = Modifier.fillMaxWidth())
        if (isRegistration) Text(if (ru) "Минимум 8 символов" else "At least 8 characters",
            color = TextMuted, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.align(Alignment.Start).padding(top = 4.dp))
        Spacer(Modifier.height(16.dp))
        Button(onClick = onContinue, enabled = username.isNotBlank() && password.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(if (ru) "Продолжить" else "Continue")
        }
        TextButton(onClick = { onModeChange(!isRegistration) }) {
            Text(if (ru) { if (isRegistration) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться" }
                else { if (isRegistration) "Already have an account? Sign in" else "Create a new account" })
        }
        if (status.isNotBlank()) Text(status, color = TextMuted, modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center)
    }
}
@Composable private fun HomeScreen(ru: Boolean, onNavigate: (String) -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Navy)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) { AppLogo(Modifier.size(42.dp)); Spacer(Modifier.width(12.dp)); Text("FluGram", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = TextMain, modifier = Modifier.weight(1f)); IconButton(onClick = { onNavigate("search") }) { Icon(Icons.Default.Search, null, tint = TextMain) }; IconButton(onClick = { onNavigate("settings") }) { Icon(Icons.Default.MoreVert, null, tint = TextMain) } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(if (ru) "Все чаты" else "All chats", color = TextMain, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); TextButton(onClick = { onNavigate("gifts") }) { Icon(Icons.Default.CardGiftcard, null); Spacer(Modifier.width(5.dp)); Text(if (ru) "Подарки" else "Gifts") } }
        listOf("FluGram" to if (ru) "Добро пожаловать!" else "Welcome to FluGram!", "Избранное" to if (ru) "Ваши заметки и файлы" else "Your notes and files", "Новости FluGram" to if (ru) "Обновления приложения" else "App updates").forEach { item -> Row(Modifier.fillMaxWidth().clickable { }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(50.dp).background(Panel2, CircleShape), contentAlignment = Alignment.Center) { Text(item.first.take(1), color = Accent, fontWeight = FontWeight.Bold) }; Spacer(Modifier.width(13.dp)); Column(Modifier.weight(1f)) { Text(item.first, color = TextMain, fontWeight = FontWeight.SemiBold); Text(item.second, color = TextMuted) }; Text("12:30", color = TextMuted) }; HorizontalDivider(color = Panel) }
        Spacer(Modifier.weight(1f)); BottomNav(ru, "chats", onNavigate)
    }
}
@Composable private fun BottomNav(ru: Boolean, selected: String, onNavigate: (String) -> Unit) {
    NavigationBar(containerColor = Panel) {
        NavigationBarItem(selected == "chats", { onNavigate("home") }, icon = { Icon(Icons.Default.Chat, null) }, label = { Text(if (ru) "Чаты" else "Chats") })
        NavigationBarItem(selected == "gifts", { onNavigate("gifts") }, icon = { Icon(Icons.Default.CardGiftcard, null) }, label = { Text(if (ru) "Подарки" else "Gifts") })
        NavigationBarItem(selected == "settings", { onNavigate("settings") }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text(if (ru) "Настройки" else "Settings") })
        NavigationBarItem(selected == "profile", { onNavigate("profile") }, icon = { AppLogo(Modifier.size(23.dp)) }, label = { Text(if (ru) "Профиль" else "Profile") })
    }
}
@Composable private fun SettingsScreen(
    ru: Boolean,
    language: String,
    onLanguage: (String) -> Unit,
    phoneVisible: Boolean,
    onPhoneVisibility: (Boolean) -> Unit,
    status: String,
    onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize().background(Navy)) {
        TopBar(if (ru) "Настройки" else "Settings", onBack)
        Column(Modifier.padding(16.dp)) {
            Text(if (ru) "Конфиденциальность" else "Privacy", color = TextMain, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (ru) "Показывать мой номер" else "Show my phone number", color = TextMain, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (ru) "Выключено: номер скрыт от других пользователей" else "Off: your number is hidden from other users",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(checked = phoneVisible, onCheckedChange = onPhoneVisibility)
            }
            if (status.isNotBlank()) {
                Text(status, color = TextMuted, modifier = Modifier.padding(vertical = 8.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text(if (ru) "Язык приложения" else "App language", color = TextMain, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            listOf("Русский", "English").forEach { item ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        .background(Panel, RoundedCornerShape(14.dp))
                        .clickable { onLanguage(item) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (item == "Русский") "🇷🇺  Русский" else "🇬🇧  English", color = TextMain, modifier = Modifier.weight(1f))
                    if (language == item) Icon(Icons.Default.Check, null, tint = Accent)
                }
            }
        }
    }
}
@Composable private fun GiftsScreen(ru: Boolean, balance: Long, onBack: () -> Unit, onGift: (Gift) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    val market = listOf(
        Gift("market_01","Розовые туфли",2109,"👠"), Gift("market_02","Серебряная птица",2167,"🕊️"),
        Gift("market_03","Золотое кольцо",2621,"💍"), Gift("market_04","Пустышка",1852,"🍼"),
        Gift("market_05","Сигара",3389,"🚬"), Gift("market_06","Часы",3569,"⌚"),
        Gift("market_07","Розовый шлем",2937,"🪖"), Gift("market_08","Автомобиль",6326,"🚙"),
        Gift("market_09","Мишка",3886,"🧸"), Gift("market_10","Кристаллы",5016,"💎"),
        Gift("market_11","Лапка",2345,"🐾"), Gift("market_12","Губы",3705,"💋"),
        Gift("market_13","Лягушка",3525,"🐸"), Gift("market_14","Лошадь",8359,"🐴"),
        Gift("market_15","Сапфировое кольцо",4428,"💍")
    )
    val collectibles = listOf(
        Gift("nft_candle","Свеча",1143,"🕯️",true), Gift("nft_monster","Монстрик",1348,"👾",true),
        Gift("nft_potion","Зелье",8105,"🧪",true), Gift("nft_jester","Шут",36537,"🤹",true),
        Gift("nft_mask","Маска",7900,"🎭",true), Gift("nft_helmet","Шлем",16161,"🪖",true),
        Gift("nft_stylus","Перо",26482,"🖋️",true), Gift("nft_crystals","Кристаллы",15161,"💠",true),
        Gift("nft_backpack","Рюкзак",40952,"🎒",true)
    )
    val shown = if (tab == 0) market else collectibles
    Column(Modifier.fillMaxSize().background(Navy)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = TextMain) }
            Text(if (ru) "Подарки" else "Gifts", color = TextMain, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            Text("⭐ $balance", color = Gold, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.align(Alignment.CenterHorizontally).background(Panel, RoundedCornerShape(28.dp)).padding(4.dp)) {
            listOf(if (ru) "Обычные" else "Regular", "NFT").forEachIndexed { i, label ->
                Box(Modifier.clip(RoundedCornerShape(24.dp)).background(if (tab == i) Panel2 else Color.Transparent).clickable { tab = i }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Text(label, color = if (tab == i) TextMain else TextMuted, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(columns = GridCells.Fixed(3), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(shown) { gift ->
                Column(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(16.dp)).background(Panel).clickable { onGift(gift) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                    Text(gift.emoji, style = MaterialTheme.typography.displayMedium, modifier = Modifier.weight(1f).wrapContentHeight(Alignment.CenterVertically))
                    Text(gift.title, color = TextMain, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    Box(Modifier.fillMaxWidth().background(Color(0xFF343A3D), RoundedCornerShape(18.dp)).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        Text("⭐ ${gift.price}", color = Gold, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
@Composable private fun ProfileScreen(ru: Boolean, username: String, verified: Boolean, balance: Long, owned: List<String>, tab: String, onTab: (String) -> Unit, onSend: () -> Unit, onBack: () -> Unit) {
    val art = mapOf(
        "market_01" to "👠","market_02" to "🕊️","market_03" to "💍","market_04" to "🍼","market_05" to "🚬",
        "market_06" to "⌚","market_07" to "🪖","market_08" to "🚙","market_09" to "🧸","market_10" to "💎",
        "market_11" to "🐾","market_12" to "💋","market_13" to "🐸","market_14" to "🐴","market_15" to "💍",
        "nft_candle" to "🕯️","nft_monster" to "👾","nft_potion" to "🧪","nft_jester" to "🤹",
        "nft_mask" to "🎭","nft_helmet" to "🪖","nft_stylus" to "🖋️","nft_crystals" to "💠","nft_backpack" to "🎒"
    )
    val shown = if (tab == "nft") owned.filter { it.startsWith("nft_") } else owned.filter { !it.startsWith("nft_") }
    Column(Modifier.fillMaxSize().background(Navy)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            AppLogo(Modifier.size(46.dp)); Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(username.ifBlank { "User" }, color = TextMain, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (verified) { Spacer(Modifier.width(5.dp)); Text("✓", color = Accent, fontWeight = FontWeight.Bold) }
                    if (owned.any { it.startsWith("nft_") }) { Spacer(Modifier.width(6.dp)); Text("NFT", color = Gold, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
                }
                Text(if (ru) "Профиль FluGram" else "FluGram profile", color = TextMuted)
            }
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = TextMain) }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).background(Panel, RoundedCornerShape(18.dp)).padding(16.dp)) {
            Text("@${username.ifBlank { "user" }}", color = TextMain, fontWeight = FontWeight.Bold)
            Text(if (ru) "Имя пользователя" else "Username", color = TextMuted)
            Spacer(Modifier.height(12.dp))
            Text(if (ru) "Баланс: ⭐ $balance" else "Balance: ⭐ $balance", color = Gold, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(if (ru) "Подарки и коллекционные NFT" else "Gifts and collectible NFTs", color = TextMain, fontWeight = FontWeight.Bold)
            Text(if (ru) "Всего: ${owned.size}" else "Total: ${owned.size}", color = TextMuted)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp).background(Panel, RoundedCornerShape(22.dp)).padding(4.dp)) {
            listOf("all" to if (ru) "Все подарки" else "All gifts", "nft" to "NFT").forEach { (key, label) ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (tab == key) Panel2 else Color.Transparent).clickable { onTab(key) }.padding(10.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = if (tab == key) TextMain else TextMuted, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(if (ru) "Здесь пока нет подарков" else "No gifts here yet", color = TextMuted)
            }
        } else {
            LazyVerticalGrid(columns = GridCells.Fixed(2), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(shown) { id ->
                    Box(Modifier.fillMaxWidth().height(145.dp).background(Panel, RoundedCornerShape(16.dp)).padding(12.dp), contentAlignment = Alignment.Center) {
                        Text(art[id] ?: "🎁", style = MaterialTheme.typography.displayLarge)
                    }
                }
            }
        }
        Button(onClick = onSend, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)) {
            Icon(Icons.Default.CardGiftcard, null); Spacer(Modifier.width(8.dp)); Text(if (ru) "Отправить подарки" else "Send gifts")
        }
        BottomNav(ru, "profile", { if (it == "home") onBack() else if (it == "gifts") onSend() })
    }
}
@Composable private fun UserSearchScreen(
    ru: Boolean, token: String?, api: FluGramApi, onBack: () -> Unit, onOpen: (String, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Pair<String, Boolean>>>(emptyList()) }
    var message by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var showCreateGroup by remember { mutableStateOf(false) }
    var groupTitle by remember { mutableStateOf("") }
    var groupMembers by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(Navy)) {
        TopBar(if (ru) "Поиск и группы" else "Search and groups", onBack)
        OutlinedTextField(value = query, onValueChange = { query = it.removePrefix("@").take(32) }, label = { Text("@username") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
        Button(onClick = {
            val t = token
            if (t == null || query.isBlank()) { message = if (ru) "Введите юзернейм" else "Enter a username"; return@Button }
            scope.launch {
                loading = true
                val rows = api.searchUsers(t, query)
                results = if (rows == null) emptyList() else (0 until rows.length()).map { i ->
                    val row = rows.getJSONObject(i)
                    row.optString("username") to row.optBoolean("is_verified", false)
                }
                message = if (results.isEmpty()) { if (ru) "Никого не найдено" else "No users found" } else ""
                loading = false
            }
        }, enabled = !loading, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(if (loading) "…" else if (ru) "Найти" else "Search")
        }
        OutlinedButton(onClick = { showCreateGroup = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Text(if (ru) "＋ Создать группу бесплатно" else "＋ Create a free group")
        }
        if (message.isNotBlank()) Text(message, color = TextMuted, modifier = Modifier.padding(16.dp))
        LazyColumn {
            items(results) { result ->
                Row(Modifier.fillMaxWidth().clickable {
                    val t = token
                    if (t != null) scope.launch {
                        val id = api.openConversation(t, result.first)
                        if (id != null) onOpen(result.first, id) else message = if (ru) "Не удалось открыть чат" else "Could not open chat"
                    }
                }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(Panel2, CircleShape), contentAlignment = Alignment.Center) {
                        Text(result.first.take(1).uppercase(), color = Accent, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("@${result.first}", color = TextMain, fontWeight = FontWeight.SemiBold)
                    if (result.second) { Spacer(Modifier.width(6.dp)); Text("✓", color = Accent, fontWeight = FontWeight.Bold) }
                }
                HorizontalDivider(color = Panel)
            }
        }
    }
    if (showCreateGroup) AlertDialog(onDismissRequest = { showCreateGroup = false }, containerColor = Panel,
        title = { Text(if (ru) "Новая группа" else "New group", color = TextMain) },
        text = { Column {
            OutlinedTextField(value = groupTitle, onValueChange = { groupTitle = it.take(80) }, label = { Text(if (ru) "Название группы" else "Group name") }, singleLine = true)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = groupMembers, onValueChange = { groupMembers = it.take(500) }, label = { Text(if (ru) "Участники через запятую" else "Members separated by commas") })
            Text(if (ru) "Можно оставить пустым и добавить участников позже." else "You can leave this empty and add members later.", color = TextMuted, style = MaterialTheme.typography.bodySmall)
        } },
        confirmButton = { TextButton(enabled = groupTitle.isNotBlank(), onClick = {
            val t = token
            if (t != null) scope.launch {
                val members = groupMembers.split(",").map { it.trim() }.filter { it.isNotBlank() }
                val id = api.createGroup(t, groupTitle, members)
                message = if (id != null) { if (ru) "Группа создана." else "Group created." } else { if (ru) "Не удалось создать группу. Проверь юзернеймы участников." else "Could not create group. Check member usernames." }
                showCreateGroup = false
            }
        }) { Text(if (ru) "Создать" else "Create") } },
        dismissButton = { TextButton(onClick = { showCreateGroup = false }) { Text(if (ru) "Отмена" else "Cancel") } })
}

@Composable private fun ChatScreen(
    ru: Boolean, token: String?, userId: String?, conversationId: String, chatName: String,
    api: FluGramApi, onBack: () -> Unit
) {
    var messages by remember { mutableStateOf<List<FluGramMessage>>(emptyList()) }
    var draft by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(token, conversationId) {
        if (token != null && conversationId.isNotBlank()) messages = api.getMessages(token, conversationId)
        loading = false
    }
    Column(Modifier.fillMaxSize().background(Navy)) {
        TopBar("@$chatName", onBack)
        if (loading) Text(if (ru) "Загружаем сообщения…" else "Loading messages…", color = TextMuted, modifier = Modifier.padding(16.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), reverseLayout = false) {
            items(messages) { item ->
                val mine = item.senderId == userId
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                    Box(Modifier.padding(vertical = 4.dp).widthIn(max = 300.dp).background(if (mine) Color(0xFF174E70) else Panel, RoundedCornerShape(16.dp)).padding(12.dp)) {
                        Text(item.body, color = TextMain)
                    }
                }
            }
        }
        if (status.isNotBlank()) Text(status, color = TextMuted, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = draft, onValueChange = { draft = it.take(10000) }, placeholder = { Text(if (ru) "Сообщение" else "Message") }, modifier = Modifier.weight(1f))
            IconButton(onClick = {
                val t = token; val u = userId; val text = draft.trim()
                if (t != null && u != null && text.isNotEmpty()) scope.launch {
                    val sent = api.sendMessage(t, conversationId, u, text)
                    if (sent) { draft = ""; messages = api.getMessages(t, conversationId); status = "" }
                    else status = if (ru) "Не удалось отправить сообщение" else "Message could not be sent"
                }
            }) { Icon(Icons.Default.Send, null, tint = Accent) }
        }
    }
}

@Composable private fun TopBar(title: String, onBack: () -> Unit) { Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = TextMain) }; Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextMain) } }
