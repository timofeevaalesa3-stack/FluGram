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
private data class Gift(val title: String, val price: String, val image: Int, val collectible: Boolean = true)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { FluGramApp() } }
}

@Composable
private fun FluGramApp() {
    var page by remember { mutableStateOf("welcome") }
    var phone by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var isRegistration by remember { mutableStateOf(true) }
    var otpCode by remember { mutableStateOf("") }
    var token by remember { mutableStateOf<String?>(null) }
    var userId by remember { mutableStateOf<String?>(null) }
    var phoneVisible by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var language by remember { mutableStateOf("Русский") }
    var selectedGift by remember { mutableStateOf<Gift?>(null) }
    var showRecipients by remember { mutableStateOf(false) }
    var showBuyNotice by remember { mutableStateOf(false) }
    var profileTab by remember { mutableStateOf("all") }
    val owned = remember { mutableStateListOf("gift_teddy", "gift_heart") }
    val scope = rememberCoroutineScope()
    val api = remember { FluGramApi() }
    val ru = language == "Русский"
    MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Navy, surface = Panel, onBackground = TextMain, onSurface = TextMain)) {
        when (page) {
            "welcome", "auth" -> AuthScreen(
                ru = ru,
                phone = phone,
                onPhone = { phone = it },
                username = username,
                onUsername = { username = it },
                isRegistration = isRegistration,
                onModeChange = { isRegistration = it; status = "" },
                status = status,
                onContinue = {
                    scope.launch {
                        status = if (ru) "Отправляем SMS…" else "Sending SMS…"
                        val result = api.sendPhoneOtp(
                            phone.trim(),
                            if (isRegistration) username.trim() else null,
                            isRegistration
                        )
                        if (result == "OTP_SENT") {
                            status = ""
                            otpCode = ""
                            page = "verify"
                        } else status = result
                    }
                }
            )
            "verify" -> VerifyScreen(
                ru = ru,
                phone = phone,
                code = otpCode,
                onCode = { otpCode = it },
                status = status,
                onVerify = {
                    scope.launch {
                        status = if (ru) "Проверяем код…" else "Verifying code…"
                        val result = api.verifyPhoneOtp(
                            phone.trim(),
                            otpCode.trim(),
                            if (isRegistration) username.trim() else null
                        )
                        token = result.accessToken
                        userId = result.userId
                        if (result.username != null) username = result.username
                        phoneVisible = result.phoneVisible
                        status = result.message
                        if (token != null) page = "home"
                    }
                },
                onBack = { page = "auth"; status = "" }
            )
            "home" -> HomeScreen(ru, { page = it }, {
                token = null
                userId = null
                username = ""
                phone = ""
                page = "welcome"
            })
            "settings" -> SettingsScreen(
                ru = ru,
                language = language,
                onLanguage = { language = it },
                phoneVisible = phoneVisible,
                onPhoneVisibility = { visible ->
                    scope.launch {
                        val error = api.setPhoneVisibility(token, userId, visible)
                        if (error == null) {
                            phoneVisible = visible
                            status = if (ru) "Настройка сохранена" else "Setting saved"
                        } else status = error
                    }
                },
                status = status,
                onBack = { page = "home" }
            )
            "gifts" -> GiftsScreen(ru, onBack = { page = "home" }, onGift = { selectedGift = it })
            "profile" -> ProfileScreen(ru, username, owned, profileTab, { profileTab = it }, { page = "gifts" }) { page = "home" }
            else -> HomeScreen(ru, { page = it }, { page = "welcome" })
        }
        selectedGift?.let { gift ->
            AlertDialog(onDismissRequest = { selectedGift = null }, containerColor = Panel,
                title = { Text(gift.title, color = TextMain, fontWeight = FontWeight.Bold) },
                text = { Column(horizontalAlignment = Alignment.CenterHorizontally) { Image(painterResource(gift.image), null, modifier = Modifier.size(118.dp)); Text("⭐ ${gift.price}", color = Gold, fontWeight = FontWeight.Bold); Text(if (ru) "Выберите действие с подарком" else "Choose what to do with this gift", color = TextMuted) } },
                confirmButton = { TextButton(onClick = { selectedGift = null; showRecipients = true }) { Text(if (ru) "Отправить" else "Send") } },
                dismissButton = { TextButton(onClick = { owned.add("gift_market_${(1..15).random().toString().padStart(2,'0')}"); selectedGift = null; showBuyNotice = true }) { Text(if (ru) "Купить себе" else "Buy for myself") } })
        }
        if (showRecipients) AlertDialog(onDismissRequest = { showRecipients = false }, containerColor = Panel,
            title = { Text(if (ru) "Кому отправить?" else "Choose a chat", color = TextMain) },
            text = { Column { listOf("Kirill", "Избранное", "FluGram News").forEach { name -> Row(Modifier.fillMaxWidth().clickable { showRecipients = false }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(38.dp).background(Panel2, CircleShape), contentAlignment = Alignment.Center) { Text(name.take(1), color = Accent, fontWeight = FontWeight.Bold) }; Spacer(Modifier.width(12.dp)); Text(name, color = TextMain) } } } },
            confirmButton = { TextButton(onClick = { showRecipients = false }) { Text(if (ru) "Закрыть" else "Close") } })
        if (showBuyNotice) AlertDialog(onDismissRequest = { showBuyNotice = false }, containerColor = Panel,
            title = { Text(if (ru) "Добавлено в профиль" else "Added to profile", color = TextMain) },
            text = { Text(if (ru) "Подарок добавлен в демонстрационную коллекцию. Реальная оплата пока не подключена." else "The gift was added to the demo collection. Real payments are not connected yet.", color = TextMuted) },
            confirmButton = { TextButton(onClick = { showBuyNotice = false; page = "profile" }) { Text(if (ru) "Открыть профиль" else "Open profile") } })
    }
}
@Composable private fun AppLogo(modifier: Modifier = Modifier) { Image(painterResource(R.drawable.flugram_avatar), contentDescription = "FluGram", modifier = modifier.clip(RoundedCornerShape(18.dp))) }
@Composable private fun AuthScreen(
    ru: Boolean,
    phone: String,
    onPhone: (String) -> Unit,
    username: String,
    onUsername: (String) -> Unit,
    isRegistration: Boolean,
    onModeChange: (Boolean) -> Unit,
    status: String,
    onContinue: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(Navy).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AppLogo(Modifier.size(104.dp))
        Spacer(Modifier.height(16.dp))
        Text("FluGram", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, color = TextMain)
        Text(if (ru) "Общение без лишнего шума" else "Messaging without the noise", color = TextMuted)
        Spacer(Modifier.height(30.dp))
        Text(
            if (ru) { if (isRegistration) "Создать аккаунт" else "Войти в FluGram" }
            else { if (isRegistration) "Create account" else "Sign in to FluGram" },
            color = TextMain,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = phone,
            onValueChange = onPhone,
            label = { Text(if (ru) "Номер телефона" else "Phone number") },
            placeholder = { Text("+4915112345678") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        if (isRegistration) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = username,
                onValueChange = { onUsername(it.removePrefix("@").filter { ch -> ch.isLetterOrDigit() || ch == '_' }.take(32)) },
                label = { Text(if (ru) "Юзернейм" else "Username") },
                placeholder = { Text("@Sedov5") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
            Text(if (ru) "Продолжить" else "Continue")
        }
        TextButton(onClick = { onModeChange(!isRegistration) }) {
            Text(
                if (ru) {
                    if (isRegistration) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться"
                } else {
                    if (isRegistration) "Already have an account? Sign in" else "Create a new account"
                }
            )
        }
        if (status.isNotBlank()) {
            Text(status, color = TextMuted, modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center)
        }
    }
}
@Composable private fun VerifyScreen(
    ru: Boolean,
    phone: String,
    code: String,
    onCode: (String) -> Unit,
    status: String,
    onVerify: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().background(Navy).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AppLogo(Modifier.size(88.dp))
        Spacer(Modifier.height(20.dp))
        Text(if (ru) "Проверьте SMS" else "Check your SMS", color = TextMain,
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            if (ru) "Мы отправили шестизначный код на $phone" else "We sent a six-digit code to $phone",
            color = TextMuted, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = code,
            onValueChange = { value -> onCode(value.filter(Char::isDigit).take(6)) },
            label = { Text(if (ru) "Код из SMS" else "SMS code") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onVerify, enabled = code.length == 6, modifier = Modifier.fillMaxWidth()) {
            Text(if (ru) "Подтвердить" else "Verify")
        }
        TextButton(onClick = onBack) { Text(if (ru) "Назад" else "Back") }
        if (status.isNotBlank()) Text(status, color = TextMuted, modifier = Modifier.padding(top = 12.dp), textAlign = TextAlign.Center)
    }
}
@Composable private fun HomeScreen(ru: Boolean, onNavigate: (String) -> Unit, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Navy)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) { AppLogo(Modifier.size(42.dp)); Spacer(Modifier.width(12.dp)); Text("FluGram", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = TextMain, modifier = Modifier.weight(1f)); IconButton(onClick = { onNavigate("settings") }) { Icon(Icons.Default.Search, null, tint = TextMain) }; IconButton(onClick = { onNavigate("settings") }) { Icon(Icons.Default.MoreVert, null, tint = TextMain) } }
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
@Composable private fun GiftsScreen(ru: Boolean, onBack: () -> Unit, onGift: (Gift) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    val market = listOf(Gift("Розовые туфли", "2,109+", R.drawable.gift_market_01), Gift("Серебряная птица", "2,167+", R.drawable.gift_market_02), Gift("Золотое кольцо", "2,621+", R.drawable.gift_market_03), Gift("Пустышка", "1,852+", R.drawable.gift_market_04), Gift("Сигара", "3,389+", R.drawable.gift_market_05), Gift("Часы", "3,569+", R.drawable.gift_market_06), Gift("Розовый шлем", "2,937+", R.drawable.gift_market_07), Gift("Автомобиль", "6,326+", R.drawable.gift_market_08), Gift("Мишка", "3,886+", R.drawable.gift_market_09), Gift("Кристаллы", "5,016+", R.drawable.gift_market_10), Gift("Облако", "2,345+", R.drawable.gift_market_11), Gift("Губы", "3,705+", R.drawable.gift_market_12), Gift("Лягушка", "3,525+", R.drawable.gift_market_13), Gift("Лошадь", "8,359+", R.drawable.gift_market_14), Gift("Сапфировое кольцо", "4,428+", R.drawable.gift_market_15))
    val collectibles = listOf(Gift("Свеча", "1,143", R.drawable.gift_collect_01), Gift("Монстрик", "1,348", R.drawable.gift_collect_02), Gift("Свеча", "15,161", R.drawable.gift_collect_03), Gift("Зелье", "8,105", R.drawable.gift_collect_04), Gift("1984", "71,713", R.drawable.gift_collect_05), Gift("Зелье", "26,482", R.drawable.gift_collect_06), Gift("Шут", "36,537", R.drawable.gift_collect_07), Gift("Маска", "7,900", R.drawable.gift_collect_08), Gift("Шут", "40,952", R.drawable.gift_collect_09))
    val shown = if (tab == 0) market else collectibles
    Column(Modifier.fillMaxSize().background(Navy)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = TextMain) }; Text(if (ru) "Купить подарок" else "Buy a gift", color = TextMain, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), textAlign = TextAlign.Center); Text("⭐ 0", color = Gold, fontWeight = FontWeight.Bold) }
        Row(Modifier.align(Alignment.CenterHorizontally).background(Panel, RoundedCornerShape(28.dp)).padding(4.dp)) { listOf(if (ru) "Все" else "All", if (ru) "Коллекционные" else "Collectibles").forEachIndexed { i, label -> Box(Modifier.clip(RoundedCornerShape(24.dp)).background(if (tab == i) Panel2 else Color.Transparent).clickable { tab = i }.padding(horizontal = 20.dp, vertical = 10.dp)) { Text(label, color = if (tab == i) TextMain else TextMuted, fontWeight = FontWeight.SemiBold) } } }
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(columns = GridCells.Fixed(3), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            items(shown) { gift -> Column(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).background(Panel).clickable { onGift(gift) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) { Image(painterResource(gift.image), gift.title, modifier = Modifier.fillMaxWidth().weight(1f).padding(2.dp)); Box(Modifier.fillMaxWidth().background(Color(0xFF343A3D), RoundedCornerShape(18.dp)).padding(vertical = 6.dp), contentAlignment = Alignment.Center) { Text("⭐ ${gift.price}", color = Gold, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium) } } }
        }
    }
}
@Composable private fun ProfileScreen(ru: Boolean, username: String, owned: List<String>, tab: String, onTab: (String) -> Unit, onSend: () -> Unit, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val shown = if (tab == "nft") owned.filter { it.startsWith("gift_collect") } else owned
    Column(Modifier.fillMaxSize().background(Navy)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) { AppLogo(Modifier.size(46.dp)); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(username.ifBlank { "User" }, color = TextMain, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); Text(if (ru) "В сети" else "Online", color = TextMuted) }; Icon(Icons.Default.MoreVert, null, tint = TextMain) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(if (ru) "Выбрать фото" else "Photo", if (ru) "Изменить" else "Edit", if (ru) "Настройки" else "Settings").forEach { label -> Box(Modifier.weight(1f).background(Panel2, RoundedCornerShape(16.dp)).padding(vertical = 15.dp), contentAlignment = Alignment.Center) { Text(label, color = TextMain, fontWeight = FontWeight.SemiBold) } } }
        Column(Modifier.fillMaxWidth().padding(16.dp).background(Panel, RoundedCornerShape(18.dp)).padding(16.dp)) { Text("@${username.ifBlank { "user" }}", color = TextMain, fontWeight = FontWeight.Bold); Text(if (ru) "Имя пользователя" else "Username", color = TextMuted); Spacer(Modifier.height(16.dp)); Text(if (ru) "Подарки" else "Gifts", color = TextMain, fontWeight = FontWeight.Bold); Text(if (ru) "Подарки и коллекционные NFT" else "Gifts and collectible NFTs", color = TextMuted) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp).background(Panel, RoundedCornerShape(22.dp)).padding(4.dp)) {
            listOf("all" to if (ru) "Все подарки" else "All gifts", "nft" to "NFT").forEach { (key, label) -> Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (tab == key) Panel2 else Color.Transparent).clickable { onTab(key) }.padding(10.dp), contentAlignment = Alignment.Center) { Text(label, color = if (tab == key) TextMain else TextMuted, fontWeight = FontWeight.SemiBold) } }
            Box(Modifier.weight(1.3f).clickable(onClick = onSend).padding(10.dp), contentAlignment = Alignment.Center) { Text(if (ru) "+ Добавить коллекцию" else "+ Add collection", color = TextMuted, style = MaterialTheme.typography.labelMedium) }
        }
        val imageIds = if (shown.isEmpty()) listOf(R.drawable.gift_teddy, R.drawable.gift_heart) else shown.mapNotNull { name -> context.resources.getIdentifier(name, "drawable", context.packageName).takeIf { it != 0 } }
        LazyVerticalGrid(columns = GridCells.Fixed(2), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(imageIds) { id -> Box(Modifier.fillMaxWidth().height(150.dp).background(Panel, RoundedCornerShape(16.dp)).padding(12.dp), contentAlignment = Alignment.Center) { Image(painterResource(id), null, modifier = Modifier.fillMaxSize()) } } }
        Spacer(Modifier.weight(1f)); Button(onClick = onSend, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)) { Icon(Icons.Default.CardGiftcard, null); Spacer(Modifier.width(8.dp)); Text(if (ru) "Отправить подарки" else "Send gifts") }; BottomNav(ru, "profile", { if (it == "home") onBack() else if (it == "gifts") onSend() })
    }
}
@Composable private fun TopBar(title: String, onBack: () -> Unit) { Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null, tint = TextMain) }; Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = TextMain) } }
