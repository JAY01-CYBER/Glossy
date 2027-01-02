/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.playlistimport

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.jay.glossy.R
import com.jay.glossy.shared.amazonmusicimport.AmazonMusicImportManager
import com.jay.glossy.shared.deezerimport.DeezerImportManager
import com.jay.glossy.shared.playlistimport.AmazonMusicPlaylistImporter
import com.jay.glossy.shared.playlistimport.AppleMusicPlaylistImporter
import com.jay.glossy.shared.tidalimport.TidalImportManager
import com.jay.glossy.ui.utils.expressiveStaggerEntrance
import kotlinx.coroutines.delay

enum class AccountLoginProvider(
    val displayName: String,
    val title: String,
    val iconRes: Int,
) {
    APPLE_MUSIC("Apple Music", "Sign in to Apple Music", R.drawable.ic_brand_apple_music),
    DEEZER("Deezer", "Connect Deezer account", R.drawable.ic_brand_deezer),
    TIDAL("Tidal", "Connect Tidal account", R.drawable.ic_brand_tidal),
    AMAZON_MUSIC("Amazon Music", "Connect Amazon Music", R.drawable.ic_brand_amazon_music),
}

sealed interface ProviderLoginCredentials {
    data class AppleMusic(val userToken: String) : ProviderLoginCredentials
    data class Deezer(val arl: String) : ProviderLoginCredentials
    data class Tidal(val sessionId: String, val userId: String) : ProviderLoginCredentials
    data class AmazonMusic(val cookie: String, val marketplaceHost: String) : ProviderLoginCredentials
}

data class AccountPlaylistChoice(
    val id: String,
    val name: String,
    val trackCount: Int,
    val imageUrl: String?,
)

@Composable
fun ProviderAccountLoginFlow(
    provider: AccountLoginProvider,
    isAuthenticating: Boolean,
    authenticationError: String?,
    onClearAuthenticationError: () -> Unit,
    onCredentialsCaptured: (ProviderLoginCredentials) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedAmazonHost by remember(provider) { mutableStateOf<String?>(null) }

    if (provider == AccountLoginProvider.AMAZON_MUSIC && selectedAmazonHost == null) {
        AmazonMarketplacePickerDialog(
            onSelect = { selectedAmazonHost = it },
            onDismiss = onDismiss,
        )
        return
    }

    when (provider) {
        AccountLoginProvider.APPLE_MUSIC -> {
            ProviderLoginWebViewShell(
                title = provider.title,
                cookieUrl = "https://music.apple.com",
                loginUrl = "https://music.apple.com",
                extractCredentials = { cookie ->
                    AppleMusicPlaylistImporter.extractAppleMusicUserToken(cookie)
                        ?.let { ProviderLoginCredentials.AppleMusic(it) }
                },
                credentialKey = { (it as ProviderLoginCredentials.AppleMusic).userToken },
                isAuthenticating = isAuthenticating,
                authenticationError = authenticationError,
                onClearAuthenticationError = onClearAuthenticationError,
                onCredentials = onCredentialsCaptured,
                onNavigateBack = onDismiss,
            )
        }

        AccountLoginProvider.DEEZER -> {
            ProviderLoginWebViewShell(
                title = provider.title,
                cookieUrl = "https://www.deezer.com",
                loginUrl = "https://www.deezer.com/",
                extractCredentials = { cookie ->
                    DeezerImportManager.extractArl(cookie)
                        ?.let { ProviderLoginCredentials.Deezer(it) }
                },
                credentialKey = { (it as ProviderLoginCredentials.Deezer).arl },
                isAuthenticating = isAuthenticating,
                authenticationError = authenticationError,
                onClearAuthenticationError = onClearAuthenticationError,
                onCredentials = onCredentialsCaptured,
                onNavigateBack = onDismiss,
            )
        }

        AccountLoginProvider.TIDAL -> {
            ProviderLoginWebViewShell(
                title = provider.title,
                cookieUrl = "https://listen.tidal.com",
                loginUrl = "https://listen.tidal.com/login",
                extractCredentials = { cookie ->
                    TidalImportManager.extractSessionCredentials(cookie)
                        ?.let { (sid, uid) -> ProviderLoginCredentials.Tidal(sid, uid) }
                },
                credentialKey = { (it as ProviderLoginCredentials.Tidal).sessionId },
                isAuthenticating = isAuthenticating,
                authenticationError = authenticationError,
                onClearAuthenticationError = onClearAuthenticationError,
                onCredentials = onCredentialsCaptured,
                onNavigateBack = onDismiss,
            )
        }

        AccountLoginProvider.AMAZON_MUSIC -> {
            val host = selectedAmazonHost ?: return
            ProviderLoginWebViewShell(
                title = provider.title,
                cookieUrl = "https://$host",
                loginUrl = "https://$host",
                extractCredentials = { cookie ->
                    AmazonMusicImportManager.extractSessionCookie(cookie)
                        ?.let { ProviderLoginCredentials.AmazonMusic(it, host) }
                },
                credentialKey = { (it as ProviderLoginCredentials.AmazonMusic).cookie },
                isAuthenticating = isAuthenticating,
                authenticationError = authenticationError,
                onClearAuthenticationError = onClearAuthenticationError,
                onCredentials = onCredentialsCaptured,
                onNavigateBack = onDismiss,
            )
        }
    }
}

@Composable
private fun AmazonMarketplacePickerDialog(
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val hosts = remember { AmazonMusicPlaylistImporter.marketplaceHosts.sorted() }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_brand_amazon_music),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        },
        title = { Text("Choose Amazon Music Region") },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(hosts) { idx, host ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .expressiveStaggerEntrance(idx, stepDelayMs = 20L, travelPx = 14f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(host) },
                    ) {
                        Text(
                            text = host,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderLoginWebViewShell(
    title: String,
    cookieUrl: String,
    loginUrl: String,
    extractCredentials: (String) -> ProviderLoginCredentials?,
    credentialKey: (ProviderLoginCredentials) -> String,
    isAuthenticating: Boolean,
    authenticationError: String?,
    onClearAuthenticationError: () -> Unit,
    onCredentials: (ProviderLoginCredentials) -> Unit,
    onNavigateBack: () -> Unit,
) {
    val currentOnCredentials by rememberUpdatedState(onCredentials)
    var webView by remember { mutableStateOf<WebView?>(null) }
    var isPageLoading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var submittedKey by remember { mutableStateOf<String?>(null) }

    fun checkCookies() {
        val cookieHeader = CookieManager.getInstance().getCookie(cookieUrl) ?: return
        val creds = extractCredentials(cookieHeader) ?: return
        val key = credentialKey(creds)
        if (key == submittedKey) return
        submittedKey = key
        currentOnCredentials(creds)
    }

    LaunchedEffect(webView, authenticationError) {
        if (webView == null || authenticationError != null) return@LaunchedEffect
        while (submittedKey == null) {
            checkCookies()
            delay(650L)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webView?.apply {
                stopLoading()
                removeAllViews()
                destroy()
            }
        }
    }

    Dialog(
        onDismissRequest = onNavigateBack,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                painter = painterResource(R.drawable.arrow_back),
                                contentDescription = "Back",
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            },
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply webView@{
                            webView = this
                            CookieManager.getInstance().apply {
                                setAcceptCookie(true)
                                setAcceptThirdPartyCookies(this@webView, true)
                            }
                            webViewClient =
                                object : WebViewClient() {
                                    override fun onPageStarted(
                                        view: WebView,
                                        url: String?,
                                        favicon: Bitmap?,
                                    ) {
                                        isPageLoading = true
                                        pageError = null
                                        checkCookies()
                                    }

                                    override fun onPageFinished(
                                        view: WebView,
                                        url: String?,
                                    ) {
                                        isPageLoading = false
                                        checkCookies()
                                    }

                                    override fun onLoadResource(
                                        view: WebView?,
                                        url: String?,
                                    ) {
                                        super.onLoadResource(view, url)
                                        checkCookies()
                                    }

                                    override fun onReceivedError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        error: WebResourceError,
                                    ) {
                                        if (!request.isForMainFrame) return
                                        isPageLoading = false
                                        pageError = "Could not load sign-in page (${error.errorCode}). Check your connection and retry."
                                    }
                                }
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                allowFileAccess = false
                                allowContentAccess = false
                                cacheMode = WebSettings.LOAD_DEFAULT
                                userAgentString = WebSettings.getDefaultUserAgent(ctx)
                            }
                            webChromeClient = WebChromeClient()
                            loadUrl(loginUrl)
                        }
                    },
                )

                AnimatedVisibility(
                    visible = isPageLoading && pageError == null && authenticationError == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                AnimatedVisibility(
                    visible = isAuthenticating && pageError == null && authenticationError == null,
                    enter = fadeIn() + slideInVertically { it / 6 },
                    exit = fadeOut() + slideOutVertically { it / 6 },
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        tonalElevation = 6.dp,
                        shadowElevation = 8.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Text("Loading your playlists...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                (authenticationError ?: pageError)?.let { err ->
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = err,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Spacer(Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    submittedKey = null
                                    pageError = null
                                    onClearAuthenticationError()
                                    webView?.reload()
                                },
                            ) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }
        }

        BackHandler {
            if (webView?.canGoBack() == true && authenticationError == null && pageError == null) {
                webView?.goBack()
            } else {
                onNavigateBack()
            }
        }
    }
}

@Composable
fun AccountPlaylistPickerDialog(
    provider: AccountLoginProvider,
    playlists: List<AccountPlaylistChoice>,
    isLoadingTracks: Boolean,
    errorText: String?,
    onSelectPlaylist: (AccountPlaylistChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isLoadingTracks) onDismiss() },
        icon = {
            Icon(
                painter = painterResource(provider.iconRes),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        },
        title = { Text("${provider.displayName} Playlists") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (isLoadingTracks) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("Fetching playlist tracks...", style = MaterialTheme.typography.bodyMedium)
                    }
                } else if (playlists.isEmpty()) {
                    Text(
                        text = "No playlists were found on this account.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "Tap a playlist to import it into Glossy:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        itemsIndexed(playlists) { idx, pl ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                tonalElevation = 1.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .expressiveStaggerEntrance(idx, stepDelayMs = 24L, travelPx = 14f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onSelectPlaylist(pl) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (!pl.imageUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = pl.imageUrl,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.secondaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painter = painterResource(provider.iconRes),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (pl.trackCount > 0) {
                                            Text(
                                                text = "${pl.trackCount} tracks",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                errorText?.let { err ->
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                enabled = !isLoadingTracks,
                onClick = onDismiss,
            ) {
                Text("Close")
            }
        },
    )
}
