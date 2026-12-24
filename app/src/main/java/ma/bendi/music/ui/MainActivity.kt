package ma.bendi.music.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import ma.bendi.music.data.MiniRules
import ma.bendi.music.data.Repo
import ma.bendi.music.data.Track

class MainActivity : ComponentActivity() {
    private val vm: MainVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (vm.phase != Phase.READY && hasAudioPermission()) vm.onPermission(true)
        setContent {
            val dark = when (vm.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0),
                    navigationBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0))
            }
            BendiTheme(vm.theme) { App(vm) }
        }
    }

    private fun hasAudioPermission(): Boolean {
        val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED
    }
}

private val TOP = listOf(Screen.Home, Screen.Lib, Screen.Search, Screen.Settings)

@Composable
fun App(vm: MainVm) {
    val c = LocalBm.current
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { vm.toasts.collect { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() } }
    Box(Modifier.fillMaxSize().background(c.bg)) {
        when (vm.phase) {
            Phase.WELCOME -> Welcome(vm)
            Phase.DENIED -> Denied(vm)
            Phase.READY -> Main(vm)
        }
    }
}

@Composable
private fun permissionLauncher(vm: MainVm) = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
    val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    vm.onPermission(res[p] == true)
}

private fun permissions(): Array<String> = if (Build.VERSION.SDK_INT >= 33)
    arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

@Composable
private fun Welcome(vm: MainVm) {
    val c = LocalBm.current
    val launcher = permissionLauncher(vm)
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(Modifier.fillMaxWidth(.7f))
        Spacer(Modifier.height(28.dp))
        Text("Toute ta musique, rangée comme tu l’as rangée.", style = Display.copy(fontSize = 26.sp), color = c.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text("BendiMusic lit les fichiers audio de ton téléphone et de ta carte SD. Les vocaux WhatsApp, les appels et les sonneries restent à l’écart. Rien ne quitte ton téléphone.", color = c.mut, textAlign = TextAlign.Center, fontSize = 15.sp)
        Spacer(Modifier.height(28.dp))
        Button(onClick = { launcher.launch(permissions()) }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Autoriser l’accès à ma musique") }
        Spacer(Modifier.height(10.dp))
        Text("Android va te demander l’accès à la musique et aux notifications (pour les commandes sur l’écran verrouillé).", color = c.mut, fontSize = 12.5.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Denied(vm: MainVm) {
    val c = LocalBm.current
    val ctx = LocalContext.current
    val launcher = permissionLauncher(vm)
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Sans accès à ta musique, la bibliothèque reste vide.", style = Display.copy(fontSize = 24.sp), color = c.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Text("Si Android ne repose plus la question, ouvre les réglages de l’application, puis Autorisations › Musique et audio › Autoriser.", color = c.mut, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = { launcher.launch(permissions()) }, modifier = Modifier.fillMaxWidth()) { Text("Réessayer") }
        OutlinedButton(onClick = {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }, modifier = Modifier.fillMaxWidth()) { Text("Ouvrir les réglages") }
    }
}

@Composable
private fun Main(vm: MainVm) {
    val c = LocalBm.current
    val lib by Repo.lib.collectAsState()
    var menuFor by remember { mutableStateOf<Track?>(null) }
    var ficheFor by remember { mutableStateOf<Track?>(null) }
    var folderMenu by remember { mutableStateOf<String?>(null) }
    val top = vm.top
    BackHandler(enabled = vm.stack.size > 1 || top != Screen.Home) { vm.back() }

    if (top == Screen.Player) {
        PlayerScreen(vm, lib) { menuFor = it }
    } else {
        val cur = vm.current()
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).statusBarsPadding()) {
                val pad = PaddingValues(bottom = 16.dp)
                when (val s = top) {
                    Screen.Home -> HomeScreen(vm, lib, pad)
                    Screen.Lib -> LibraryScreen(vm, lib, pad) { menuFor = it }
                    Screen.Search -> SearchScreen(vm, lib, pad) { menuFor = it }
                    Screen.Settings -> SettingsScreen(vm, lib, pad)
                    is Screen.Detail -> DetailScreen(vm, lib, s, pad, { menuFor = it }, { folderMenu = it })
                    Screen.Review -> ReviewScreen(vm, lib, pad)
                    Screen.Hidden -> HiddenScreen(vm, lib, pad)
                    Screen.Excl -> ExclScreen(vm, lib, pad)
                    Screen.ExclFolders -> ExclFoldersScreen(vm, lib, pad)
                    Screen.PickFolder -> PickFolderScreen(vm, lib, pad)
                    Screen.Player -> {}
                }
            }
            if (cur != null && MiniRules.visible(vm.curKey, vm.miniClosed)) MiniPlayer(vm, lib, cur)
            run {
                NavigationBar(containerColor = c.surf, tonalElevation = 0.dp) {
                    listOf(Triple(Screen.Home, "Accueil", Icons.Rounded.Home), Triple(Screen.Lib, "Bibliothèque", Icons.Rounded.LibraryMusic),
                        Triple(Screen.Search, "Rechercher", Icons.Rounded.Search), Triple(Screen.Settings, "Réglages", Icons.Rounded.Settings)).forEach { (s, l, ic) ->
                        NavigationBarItem(selected = vm.stack.first() == s, onClick = { vm.tab(s) }, icon = { Icon(ic, null) }, label = { Text(l, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(selectedIconColor = c.acc, selectedTextColor = c.ink, indicatorColor = c.accSoft, unselectedIconColor = c.mut, unselectedTextColor = c.mut))
                    }
                }
            }
        }
    }
    menuFor?.let { t -> TrackMenu(vm, lib, t, onFiche = { menuFor = null; ficheFor = t }, onDismiss = { menuFor = null }) }
    ficheFor?.let { t -> FicheDialog(lib, t) { ficheFor = null } }
    folderMenu?.let { id -> FolderMenu(vm, id) { folderMenu = null } }
    vm.scanReport?.let { r -> ScanResultDialog(r) { vm.scanReport = null } }
    vm.askResume?.let { p -> ResumeDialog(vm, lib, p) }
}
