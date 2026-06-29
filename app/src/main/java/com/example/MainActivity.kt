package com.example

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    // Storage for file picker callback from WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    // Register file chooser activity launcher
    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data: Intent? = result.data
        val results: Array<Uri>? = if (result.resultCode == RESULT_OK) {
            val dataString = data?.dataString
            val clipData = data?.clipData
            if (clipData != null) {
                val uris = Array(clipData.itemCount) { i -> clipData.getItemAt(i).uri }
                uris
            } else if (dataString != null) {
                arrayOf(Uri.parse(dataString))
            } else {
                null
            }
        } else {
            null
        }
        filePathCallback?.onReceiveValue(results)
        filePathCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AIStudioAppContainer()
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Composable
    fun AIStudioAppContainer() {
        var loadingProgress by remember { mutableStateOf(0) }
        var isDesktopMode by remember { mutableStateOf(false) }
        var canGoBack by remember { mutableStateOf(false) }
        var canGoForward by remember { mutableStateOf(false) }
        var isFirstLoadComplete by remember { mutableStateOf(false) }
        var webViewInstance by remember { mutableStateOf<WebView?>(null) }
        var isMenuExpanded by remember { mutableStateOf(false) }

        val context = LocalContext.current
        val initialUrl = "https://aistudio.google.com/"

        // System back navigation interceptor
        BackHandler(enabled = canGoBack) {
            webViewInstance?.goBack()
        }

        Box(modifier = Modifier.fillMaxSize().background(Color(0xFFF8F9FF))) {
            
            // Core WebView integration wrapped in Jetpack Compose
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewInstance = this
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )

                        // Accept system and third party cookies to persist session tokens and Google logins
                        val webView = this
                        CookieManager.getInstance().apply {
                            setAcceptCookie(true)
                            setAcceptThirdPartyCookies(webView, true)
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                canGoBack = view?.canGoBack() ?: false
                                canGoForward = view?.canGoForward() ?: false
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                canGoBack = view?.canGoBack() ?: false
                                canGoForward = view?.canGoForward() ?: false
                                CookieManager.getInstance().flush() // Flush cookies securely to disk
                                if (loadingProgress >= 100) {
                                    isFirstLoadComplete = true
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadingProgress = newProgress
                                canGoBack = view?.canGoBack() ?: false
                                canGoForward = view?.canGoForward() ?: false
                                if (newProgress >= 100) {
                                    isFirstLoadComplete = true
                                }
                            }

                            // Wire up file picker for uploads inside AI Studio (images, audio, code files)
                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                this@MainActivity.filePathCallback?.onReceiveValue(null)
                                this@MainActivity.filePathCallback = filePathCallback

                                val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                    type = "*/*"
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                }

                                try {
                                    fileChooserLauncher.launch(intent)
                                } catch (e: Exception) {
                                    this@MainActivity.filePathCallback = null
                                    return false
                                }
                                return true
                            }
                        }

                        // Apply standard responsive webview settings
                        applyWebSettings(this, isDesktopMode)
                        loadUrl(initialUrl)
                    }
                },
                update = { webView ->
                    // Reapply user-agent changes securely when mode toggles
                    val currentAgent = webView.settings.userAgentString
                    val isCurrentAgentDesktop = currentAgent.contains("X11; Linux x86_64")
                    if (isCurrentAgentDesktop != isDesktopMode) {
                        applyWebSettings(webView, isDesktopMode)
                        webView.reload()
                    }
                },
                modifier = Modifier.fillMaxSize().testTag("google_ai_studio_webview")
            )

            // Sleek progress indicator at the top of the viewport
            if (loadingProgress < 100) {
                LinearProgressIndicator(
                    progress = { loadingProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(3.dp)
                        .align(Alignment.TopCenter)
                        .testTag("webview_progress_bar"),
                    color = Color(0xFFDC2626), // Studio Red Progress accent
                    trackColor = Color(0xFFE1E2E9)
                )
            }

            // Collapsible floating control bar (Console)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Control menu sub-actions (Speed Dial)
                    AnimatedVisibility(
                        visible = isMenuExpanded,
                        enter = fadeIn(animationSpec = tween(200)) + scaleIn(animationSpec = tween(200)),
                        exit = fadeOut(animationSpec = tween(150)) + scaleOut(animationSpec = tween(150))
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Home Button
                            FloatingActionMenuItem(
                                icon = Icons.Default.Home,
                                text = "Home",
                                onClick = {
                                    isMenuExpanded = false
                                    webViewInstance?.loadUrl(initialUrl)
                                }
                            )
                            // Desktop Mode Toggle Button
                            FloatingActionMenuItem(
                                icon = if (isDesktopMode) Icons.Default.PhoneAndroid else Icons.Default.Monitor,
                                text = if (isDesktopMode) "Mobile Mode" else "Desktop Mode",
                                onClick = {
                                    isMenuExpanded = false
                                    isDesktopMode = !isDesktopMode
                                }
                            )
                            // Refresh Button
                            FloatingActionMenuItem(
                                icon = Icons.Default.Refresh,
                                text = "Refresh",
                                onClick = {
                                    isMenuExpanded = false
                                    webViewInstance?.reload()
                                }
                            )
                            // Forward Button
                            FloatingActionMenuItem(
                                icon = Icons.Default.ArrowForward,
                                text = "Forward",
                                enabled = canGoForward,
                                onClick = {
                                    isMenuExpanded = false
                                    if (canGoForward) webViewInstance?.goForward()
                                }
                            )
                            // Back Button
                            FloatingActionMenuItem(
                                icon = Icons.Default.ArrowBack,
                                text = "Back",
                                enabled = canGoBack,
                                onClick = {
                                    isMenuExpanded = false
                                    if (canGoBack) webViewInstance?.goBack()
                                }
                            )
                        }
                    }

                    // Main FAB Menu Toggle - Premium Polished Design
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .shadow(8.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(1.dp, Color(0xFFE1E2E9), CircleShape)
                            .clickable { isMenuExpanded = !isMenuExpanded }
                            .testTag("floating_menu_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isMenuExpanded) Icons.Default.Close else Icons.Default.Menu,
                            contentDescription = "Controls Menu",
                            tint = Color(0xFF001D35),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // High-End Splash Loading Screen matching "Professional Polish" guidelines
            AnimatedVisibility(
                visible = !isFirstLoadComplete,
                enter = fadeIn(),
                exit = fadeOut(animationSpec = tween(600))
            ) {
                SplashOverlayScreen()
            }
        }
    }
}

// Individual menu item button in our Speed Dial Overlay
@Composable
fun FloatingActionMenuItem(
    icon: ImageVector,
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val opacity = if (enabled) 1.0f else 0.4f
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .shadow(4.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = opacity))
            .border(1.dp, Color(0xFFE1E2E9), RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("menu_item_${text.lowercase().replace(" ", "_")}")
    ) {
        Text(
            text = text,
            color = Color(0xFF1B1B1F).copy(alpha = opacity),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = icon,
            contentDescription = text,
            tint = Color(0xFF4285F4).copy(alpha = opacity),
            modifier = Modifier.size(16.dp)
        )
    }
}

// Beautiful glowing Splash Loading Screen overlay
@Composable
fun SplashOverlayScreen() {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(4000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotate"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF8F9FF)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Spinning gradient outer ring
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .shadow(12.dp, CircleShape)
                    .clip(CircleShape)
                    .background(
                        Brush.sweepGradient(
                            colors = listOf(
                                Color(0xFF4285F4),
                                Color(0xFF8B5CF6),
                                Color(0xFFEC4899),
                                Color(0xFF4285F4)
                            )
                        )
                    )
                    .rotate(rotationAngle),
                contentAlignment = Alignment.Center
            ) {
                // Inner white core to preserve ring aesthetic
                Box(
                    modifier = Modifier
                        .size(108.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    // Pulsing central logo resembling the red Studio accent icon
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFDC2626)) // Studio Red accent color
                            .rotate(-rotationAngle), // Counter rotate to keep upright
                        contentAlignment = Alignment.Center
                    ) {
                        // Inner white display screen accent
                        Box(
                            modifier = Modifier
                                .size(26.dp, 16.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Typography branding
            Text(
                text = "Google AI Studio",
                color = Color(0xFF001D35),
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 0.5.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Professional Native Replica",
                color = Color(0xFF44474E),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp
            )

            Spacer(modifier = Modifier.height(48.dp))

            CircularProgressIndicator(
                color = Color(0xFF4285F4),
                strokeWidth = 3.dp,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

fun applyWebSettings(webView: WebView, isDesktopMode: Boolean) {
    webView.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        databaseEnabled = true
        useWideViewPort = true
        loadWithOverviewMode = true
        cacheMode = WebSettings.LOAD_DEFAULT
        allowFileAccess = true
        allowContentAccess = true
        mediaPlaybackRequiresUserGesture = false

        // Interactive zoom controls
        supportZoom()
        builtInZoomControls = true
        displayZoomControls = false

        // Standard Google Sign-In requires hiding standard WebView identifiers
        if (isDesktopMode) {
            userAgentString = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/119.0.0.0 Safari/537.36"
        } else {
            // High quality standard browser signature that prevents blocked Sign-In pages
            userAgentString = "Mozilla/5.0 (Linux; Android 13; Pixel 7 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/116.0.0.0 Mobile Safari/537.36"
        }
    }
}
