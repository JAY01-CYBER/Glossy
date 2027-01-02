/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.jay.glossy.R
import com.jay.glossy.shared.amazonmusicimport.AmazonMusicImportManager
import com.jay.glossy.shared.deezerimport.DeezerImportManager
import com.jay.glossy.shared.playlistimport.AmazonMusicPlaylistImporter
import com.jay.glossy.shared.playlistimport.AppleMusicPlaylistImporter
import com.jay.glossy.shared.spotifyimport.KmpSpotifyAccountImporter
import com.jay.glossy.shared.tidalimport.TidalImportManager
import com.jay.glossy.shared.ui.components.expressiveStaggerEntrance
import kotlinx.coroutines.delay

enum class AccountLoginProvider(
    val displayName: String,
    val title: String,
    val iconRes: Int,
) {
    SPOTIFY("Spotify", "Sign in to Spotify", R.drawable.ic_brand_spotify),
    APPLE_MUSIC("Apple Music", "Sign in to Apple Music", R.drawable.ic_brand_apple_music),
    DEEZER("Deezer", "Connect Deezer", R.drawable.ic_brand_deezer),
    TIDAL("Tidal", "Connect Tidal", R.drawable.ic_brand_tidal),
    AMAZON_MUSIC("Amazon Music", "Connect Amazon Music", R.drawable.ic_brand_amazon_music),
}

sealed interface ProviderLoginCredentials {
    data class Spotify(val spDc: String) : ProviderLoginCredentials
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
    val isLikedSongs: Boolean = false,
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
        AccountLoginProvider.SPOTIFY -> {
            ExpressiveProviderLoginWebView(
                provider = provider,
                domainLabel = "open.spotify.com",
                cookieUrl = "https://open.spotify.com",
                loginUrl = "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F",
                extractCredentials = { cookie ->
                    KmpSpotifyAccountImporter.extractSpDc(cookie)
                        ?.let { ProviderLoginCredentials.Spotify(it) }
                },
                credentialKey = { (it as ProviderLoginCredentials.Spotify).spDc },
                isAuthenticating = isAuthenticating,
                authenticationError = authenticationError,
                onClearAuthenticationError = onClearAuthenticationError,
                onCredentials = onCredentialsCaptured,
                onNavigateBack = onDismiss,
            )
        }

        AccountLoginProvider.APPLE_MUSIC -> {
            ExpressiveProviderLoginWebView(
                provider = provider,
                domainLabel = "music.apple.com",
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
            ExpressiveProviderLoginWebView(
                provider = provider,
                domainLabel = "deezer.com",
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
            ExpressiveProviderLoginWebView(
                provider = provider,
                domainLabel = "listen.tidal.com",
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
            ExpressiveProviderLoginWebView(
                provider = provider,
                domainLabel = host,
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
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_brand_amazon_music),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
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
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .expressiveStaggerEntrance(idx, stepDelayMs = 18L, travelPx = 12f)
                            .clip(RoundedCornerShape(16.dp))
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
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text("Cancel")
            }
        },
    )
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ExpressiveProviderLoginWebView(
    provider: AccountLoginProvider,
    domainLabel: String,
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
            delay(550L)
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
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                // Material 3 Expressive Pill Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalIconButton(onClick = onNavigateBack) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = "Back",
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(provider.iconRes),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = provider.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_login_lock),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = domainLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    FilledTonalIconButton(
                        onClick = {
                            pageError = null
                            onClearAuthenticationError()
                            webView?.reload()
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_login_refresh),
                            contentDescription = "Reload",
                        )
                    }
                }

                // Rounded Expressive WebView Container
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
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
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                        ) {
                            LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        AnimatedVisibility(
                            visible = isAuthenticating && pageError == null && authenticationError == null,
                            enter = fadeIn() + scaleIn(initialScale = 0.92f),
                            exit = fadeOut() + scaleOut(targetScale = 0.92f),
                            modifier = Modifier.align(Alignment.Center),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shadowElevation = 10.dp,
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    ContainedLoadingIndicator()
                                    Text(
                                        text = "Connecting ${provider.displayName}...",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Loading your playlists & liked songs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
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
                                        .padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.errorContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(provider.iconRes),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }
                                    Spacer(Modifier.height(16.dp))
                                    Text(
                                        text = err,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                    Spacer(Modifier.height(20.dp))
                                    Button(
                                        onClick = {
                                            submittedKey = null
                                            pageError = null
                                            onClearAuthenticationError()
                                            webView?.reload()
                                        },
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Text("Try again")
                                    }
                                }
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
